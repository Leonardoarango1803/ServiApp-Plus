package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
import pe.gestion.compartido.api.InventarioResumen;
import pe.gestion.compartido.api.InventarioResumen.TrasladosSede;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.api.SedeConsulta.SedeInfo;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Costos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.ventas.VentasApi;
import pe.gestion.ventas.VentasApi.LineaVendida;
import pe.gestion.ventas.datos.RepositoriosVentas.VentaRepositorio;

/**
 * Comparativo de sedes en un rango: ventas, número y ticket promedio de las ventas detalladas, margen bruto,
 * diferencias de caja, valor del stock y traslados. Un indicador cuyo módulo no está activo sale vacío y se marca en
 * {@code noDisponibles}. Sin {@code INVENTARIO:COSTOS} salen vacíos los indicadores al costo, nombrados en
 * {@code ocultos}. {@code ventaSinCosto} acompaña al margen bruto: se calcula, se oculta y falta con él.
 */
@Service
public class ComparativoSedes {

    public static final String DIFERENCIAS_CAJA = "DIFERENCIAS_CAJA";
    public static final String VALOR_STOCK = "VALOR_STOCK";
    public static final String TRASLADOS = "TRASLADOS";
    public static final String MARGEN_BRUTO = "MARGEN_BRUTO";
    public static final String VALOR_TRASLADOS = "VALOR_TRASLADOS";

    /**
     * {@code margenBruto}: lo vendido con costo (después de descuentos y cupón, sin el cargo de envío) menos su
     * costo; vacío si la sede solo vendió productos sin costo, y 0 si no tuvo ventas detalladas.
     * {@code ventaSinCosto}: la venta neta que quedó fuera del margen (cambio margen-reportes-sin-costo).
     */
    public record Fila(UUID sedeId, String codigo, String sede, boolean activa, BigDecimal ventas, int numeroVentas,
                       BigDecimal ticketPromedio, BigDecimal margenBruto, BigDecimal ventaSinCosto,
                       BigDecimal diferenciasCaja, BigDecimal valorStock, TrasladosSede traslados) {

        Fila sinCostos() {
            return new Fila(sedeId, codigo, sede, activa, ventas, numeroVentas, ticketPromedio, null, null,
                    diferenciasCaja, null, traslados == null ? null : traslados.sinValores());
        }
    }

    /** Margen de una sede: suma solo lo que tiene costo (regla D1 de margen-ventas-sin-costo). */
    private static final class Margen {
        BigDecimal margen = BigDecimal.ZERO, sinCosto = BigDecimal.ZERO;
        boolean conCosto, faltaCosto;

        /** {@code costo} nulo = sin costo. */
        void sumar(BigDecimal neto, BigDecimal costo) {
            if (costo == null) {
                faltaCosto = true;
                sinCosto = sinCosto.add(neto);
            } else {
                conCosto = true;
                margen = margen.add(neto.subtract(costo));
            }
        }

        void sumar(Margen m) {
            margen = margen.add(m.margen);
            sinCosto = sinCosto.add(m.sinCosto);
            conCosto |= m.conCosto;
            faltaCosto |= m.faltaCosto;
        }

        /** Redondeado a 2 decimales; vacío si todo lo vendido no tiene costo. */
        BigDecimal margen() {
            return faltaCosto && !conCosto ? null : margen.setScale(2, RoundingMode.HALF_UP);
        }
    }

    public record Comparativo(LocalDate desde, LocalDate hasta, List<Fila> sedes, Fila total,
                              List<String> noDisponibles, List<String> ocultos) {}

    private final ResumenVentas resumen;
    private final VentaRepositorio ventas;
    private final SedeConsulta sedes;
    private final AccesoModulo modulos;
    private final ObjectProvider<CajaResumen> caja;
    private final ObjectProvider<InventarioResumen> inventario;
    private final VentasApi lineas;
    private final InventarioApi costos;

    ComparativoSedes(ResumenVentas resumen, VentaRepositorio ventas, SedeConsulta sedes, AccesoModulo modulos,
                     ObjectProvider<CajaResumen> caja, ObjectProvider<InventarioResumen> inventario, VentasApi lineas,
                     InventarioApi costos) {
        this.lineas = lineas;
        this.costos = costos;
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

        boolean conCostos = Costos.visibles();
        List<String> ocultos = inv == null || conCostos ? List.of()
                : List.of(MARGEN_BRUTO, VALOR_STOCK, VALOR_TRASLADOS);

        Map<UUID, Margen> margen = inv != null && conCostos ? margen(d, h) : Map.of();
        Map<UUID, BigDecimal> diferencias = cj == null ? Map.of() : cj.diferencias(d, h);
        Map<UUID, BigDecimal> stock = inv == null || !conCostos ? Map.of() : inv.valorStock();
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
                    inv == null ? null : margen.getOrDefault(s.id(), new Margen()).margen(),
                    inv == null ? null : margen.getOrDefault(s.id(), new Margen()).sinCosto,
                    cj == null ? null : diferencias.getOrDefault(s.id(), BigDecimal.ZERO),
                    inv == null ? null : stock.getOrDefault(s.id(), BigDecimal.ZERO),
                    inv == null ? null : traslados.getOrDefault(s.id(), TrasladosSede.CERO)));
        }
        Fila total = total(filas, detallado, margen, inv != null, cj != null);
        if (!conCostos) {
            filas = filas.stream().map(Fila::sinCostos).toList();
            total = total.sinCostos();
        }
        return new Comparativo(d, h, filas, total, noDisponibles, ocultos);
    }

    /**
     * Margen de las ventas detalladas confirmadas de cada sede (una venta devuelta por completo no cuenta). Las líneas
     * del mismo producto en una venta se juntan, con el cupón ya repartido, y se les resta el costo con que el
     * producto salió en el movimiento de la venta, sin redondear: el margen se redondea una vez, al armar la fila. Sin
     * movimiento o con costo 0, el producto no tiene costo y su venta va a {@code sinCosto}. El cargo de envío no es
     * una línea: no entra.
     */
    private Map<UUID, Margen> margen(LocalDate d, LocalDate h) {
        Set<UUID> noConfirmadas = new HashSet<>(ventas.noConfirmadasEntre(d.atStartOfDay(Fechas.ZONA)
                .toOffsetDateTime(), h.plusDays(1).atStartOfDay(Fechas.ZONA).toOffsetDateTime()));
        Map<String, LineaVendida> primera = new LinkedHashMap<>();
        Map<String, BigDecimal> netos = new HashMap<>();
        for (LineaVendida l : lineas.lineasVendidas(d, h, null, null)) {
            if (noConfirmadas.contains(l.ventaId())) continue;
            String clave = l.ventaId() + "/" + l.productoId();
            primera.putIfAbsent(clave, l);
            netos.merge(clave, l.neto(), BigDecimal::add);
        }
        Map<UUID, Map<UUID, BigDecimal>> salidas = primera.isEmpty() ? Map.of() : costos.costosDeSalida(
                primera.values().stream().map(LineaVendida::movimientoId).filter(java.util.Objects::nonNull)
                        .distinct().toList());
        Map<UUID, Margen> r = new HashMap<>();
        primera.forEach((clave, l) -> {
            BigDecimal costo = l.movimientoId() == null ? null
                    : salidas.getOrDefault(l.movimientoId(), Map.of()).get(l.productoId());
            if (costo != null && costo.signum() == 0) costo = null;
            r.computeIfAbsent(l.sedeId(), k -> new Margen()).sumar(netos.get(clave), costo);
        });
        return r;
    }

    private static BigDecimal ticket(BigDecimal total, int n) {
        return n == 0 ? null : total.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
    }

    private static Fila total(List<Fila> filas, Map<UUID, BigDecimal> detallado, Map<UUID, Margen> margenes,
                              boolean conInventario, boolean conCaja) {
        BigDecimal ventas = BigDecimal.ZERO;
        BigDecimal det = BigDecimal.ZERO;
        Margen margen = new Margen();
        BigDecimal diferencias = BigDecimal.ZERO;
        BigDecimal stock = BigDecimal.ZERO;
        TrasladosSede traslados = TrasladosSede.CERO;
        int n = 0;
        for (Fila f : filas) {
            ventas = ventas.add(f.ventas());
            det = det.add(detallado.getOrDefault(f.sedeId(), BigDecimal.ZERO));
            n += f.numeroVentas();
            if (conInventario) {
                Margen m = margenes.get(f.sedeId());
                if (m != null) margen.sumar(m);
                stock = stock.add(f.valorStock());
                traslados = traslados.mas(f.traslados());
            }
            if (conCaja) diferencias = diferencias.add(f.diferenciasCaja());
        }
        return new Fila(null, null, "Total", true, ventas, n, ticket(det, n), conInventario ? margen.margen() : null,
                conInventario ? margen.sinCosto : null, conCaja ? diferencias : null, conInventario ? stock : null,
                conInventario ? traslados : null);
    }
}
