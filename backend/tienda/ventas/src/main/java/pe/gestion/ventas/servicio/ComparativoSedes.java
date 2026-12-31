package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.CajaResumen;
import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.InventarioResumen;
import pe.gestion.compartido.api.InventarioResumen.TrasladosSede;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.api.SedeConsulta.SedeInfo;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.ventas.datos.RepositoriosVentas.VentaRepositorio;
import pe.gestion.ventas.datos.Venta;

/**
 * Comparativo de sedes en un rango: ventas, número y ticket promedio de las ventas detalladas, margen bruto,
 * diferencias de caja, valor del stock y traslados. Un indicador cuyo módulo no está activo sale vacío y se marca en
 * {@code noDisponibles}.
 */
@Service
public class ComparativoSedes {

    public static final String DIFERENCIAS_CAJA = "DIFERENCIAS_CAJA";
    public static final String VALOR_STOCK = "VALOR_STOCK";
    public static final String TRASLADOS = "TRASLADOS";
    public static final String MARGEN_BRUTO = "MARGEN_BRUTO";
    public static final String VALOR_TRASLADOS = "VALOR_TRASLADOS";

    public record Fila(UUID sedeId, String codigo, String sede, boolean activa, BigDecimal ventas, int numeroVentas,
                       BigDecimal ticketPromedio, BigDecimal margenBruto, BigDecimal diferenciasCaja,
                       BigDecimal valorStock, TrasladosSede traslados) {}

    /**
     * {@code ocultos}: indicadores al costo que el usuario no ve porque le falta {@code INVENTARIO:COSTOS}; un
     * indicador está en una sola de las dos listas.
     */
    public record Comparativo(LocalDate desde, LocalDate hasta, List<Fila> sedes, Fila total,
                              List<String> noDisponibles, List<String> ocultos) {}

    private final ResumenVentas resumen;
    private final VentaRepositorio ventas;
    private final SedeConsulta sedes;
    private final AccesoModulo modulos;
    private final ObjectProvider<CajaResumen> caja;
    private final ObjectProvider<InventarioResumen> inventario;

    ComparativoSedes(ResumenVentas resumen, VentaRepositorio ventas, SedeConsulta sedes, AccesoModulo modulos,
                     ObjectProvider<CajaResumen> caja, ObjectProvider<InventarioResumen> inventario) {
        this.resumen = resumen;
        this.ventas = ventas;
        this.sedes = sedes;
        this.modulos = modulos;
        this.caja = caja;
        this.inventario = inventario;
    }

    @Transactional(readOnly = true)
    public Comparativo comparar(LocalDate desde, LocalDate hasta, List<UUID> sedeIds) {
        LocalDate h = hasta == null ? Fechas.hoy() : hasta;
        LocalDate d = desde == null ? h.withDayOfMonth(1) : desde;
        if (h.isBefore(d)) {
            throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
        }
        if (d.plusDays(366).isBefore(h)) {
            throw ErrorNegocio.validacion("hasta", "El rango máximo es de 366 días");
        }
        Set<UUID> pedidas = new LinkedHashSet<>();
        if (sedeIds != null) {
            sedeIds.stream().filter(java.util.Objects::nonNull).forEach(s -> pedidas.add(sedes.resolver(s)));
        }

        // Ventas por sede (detalladas y reportes diarios), con el alcance del usuario.
        Map<UUID, BigDecimal> totales = new HashMap<>();
        Map<UUID, BigDecimal> detallado = new HashMap<>();
        Map<UUID, Integer> numero = new HashMap<>();
        for (ResumenVentas.Dia dia : resumen.resumen(d, h, null).dias()) {
            totales.merge(dia.sedeId(), dia.total(), BigDecimal::add);
            if (dia.totalDetallado() != null) detallado.merge(dia.sedeId(), dia.totalDetallado(), BigDecimal::add);
            numero.merge(dia.sedeId(), dia.ventasDetalladas(), Integer::sum);
        }

        List<String> noDisponibles = new ArrayList<>();
        InventarioResumen inv = modulos.activo(Modulos.INVENTARIO) ? inventario.getIfAvailable() : null;
        CajaResumen cj = modulos.activo(Modulos.CAJA) ? caja.getIfAvailable() : null;
        if (cj == null) noDisponibles.add(DIFERENCIAS_CAJA);
        if (inv == null) {
            noDisponibles.add(MARGEN_BRUTO);
            noDisponibles.add(VALOR_STOCK);
            noDisponibles.add(TRASLADOS);
        }
        // Sin el permiso no se consultan el costo de lo vendido ni el valor del stock (D7). El valor de los traslados
        // se quita también: dividido entre las unidades daría el costo.
        boolean verCostos = UsuarioActual.permisos().contains(FuenteReporte.PERMISO_COSTOS);
        List<String> ocultos = inv != null && !verCostos ? List.of(MARGEN_BRUTO, VALOR_STOCK, VALOR_TRASLADOS) : List.of();
        boolean alCosto = inv != null && verCostos;

        // Margen bruto de las ventas detalladas: total menos el costo de lo que salió del inventario.
        Map<UUID, BigDecimal> margen = new HashMap<>();
        if (alCosto) {
            List<Venta> confirmadas = ventas.entre(d.atStartOfDay(Fechas.ZONA).toOffsetDateTime(),
                            h.plusDays(1).atStartOfDay(Fechas.ZONA).toOffsetDateTime()).stream()
                    .filter(v -> Venta.CONFIRMADA.equals(v.getEstado()) && v.getMovimientoId() != null)
                    .toList();
            Map<UUID, BigDecimal> costos = inv.costoMovimientos(confirmadas.stream().map(Venta::getMovimientoId)
                    .toList());
            for (Venta v : confirmadas) {
                margen.merge(v.getSedeId(), v.getTotal().subtract(costos.getOrDefault(v.getMovimientoId(),
                        BigDecimal.ZERO)), BigDecimal::add);
            }
        }
        Map<UUID, BigDecimal> diferencias = cj == null ? Map.of() : cj.diferencias(d, h);
        Map<UUID, BigDecimal> stock = alCosto ? inv.valorStock() : Map.of();
        Map<UUID, TrasladosSede> traslados = inv == null ? Map.of() : inv.traslados(d, h);

        boolean todas = sedes.accesoTotal();
        List<Fila> filas = new ArrayList<>();
        for (SedeInfo s : sedes.todas()) {
            if (!sedes.tieneAcceso(s.id()) || (!pedidas.isEmpty() && !pedidas.contains(s.id()))) continue;
            boolean movimiento = totales.containsKey(s.id()) || diferencias.containsKey(s.id())
                    || traslados.containsKey(s.id());
            if (!s.activa() && !(todas && movimiento)) continue;
            BigDecimal det = detallado.getOrDefault(s.id(), BigDecimal.ZERO);
            int n = numero.getOrDefault(s.id(), 0);
            filas.add(new Fila(s.id(), s.codigo(), s.nombre(), s.activa(),
                    totales.getOrDefault(s.id(), BigDecimal.ZERO), n, ticket(det, n),
                    alCosto ? margen.getOrDefault(s.id(), BigDecimal.ZERO) : null,
                    cj == null ? null : diferencias.getOrDefault(s.id(), BigDecimal.ZERO),
                    alCosto ? stock.getOrDefault(s.id(), BigDecimal.ZERO) : null,
                    inv == null ? null : unidades(traslados.getOrDefault(s.id(), TrasladosSede.CERO), alCosto)));
        }
        return new Comparativo(d, h, filas, total(filas, detallado, inv != null, alCosto, cj != null), noDisponibles,
                ocultos);
    }

    /** Los traslados sin sus valores al costo, si el usuario no los ve. */
    private static TrasladosSede unidades(TrasladosSede t, boolean alCosto) {
        return alCosto ? t : new TrasladosSede(t.unidadesEnviadas(), null, t.unidadesRecibidas(), null,
                t.unidadesPerdidas(), null);
    }

    private static BigDecimal ticket(BigDecimal total, int n) {
        return n == 0 ? null : total.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
    }

    private static Fila total(List<Fila> filas, Map<UUID, BigDecimal> detallado, boolean conInventario,
                              boolean alCosto, boolean conCaja) {
        BigDecimal ventas = BigDecimal.ZERO;
        BigDecimal det = BigDecimal.ZERO;
        BigDecimal margen = BigDecimal.ZERO;
        BigDecimal diferencias = BigDecimal.ZERO;
        BigDecimal stock = BigDecimal.ZERO;
        TrasladosSede traslados = TrasladosSede.CERO;
        int n = 0;
        for (Fila f : filas) {
            ventas = ventas.add(f.ventas());
            det = det.add(detallado.getOrDefault(f.sedeId(), BigDecimal.ZERO));
            n += f.numeroVentas();
            if (alCosto) {
                margen = margen.add(f.margenBruto());
                stock = stock.add(f.valorStock());
                traslados = traslados.mas(f.traslados());
            } else if (conInventario) {
                traslados = traslados.mas(new TrasladosSede(f.traslados().unidadesEnviadas(), BigDecimal.ZERO,
                        f.traslados().unidadesRecibidas(), BigDecimal.ZERO, f.traslados().unidadesPerdidas(),
                        BigDecimal.ZERO));
            }
            if (conCaja) diferencias = diferencias.add(f.diferenciasCaja());
        }
        return new Fila(null, null, "Total", true, ventas, n, ticket(det, n), alCosto ? margen : null,
                conCaja ? diferencias : null, alCosto ? stock : null,
                conInventario ? unidades(traslados, alCosto) : null);
    }
}
