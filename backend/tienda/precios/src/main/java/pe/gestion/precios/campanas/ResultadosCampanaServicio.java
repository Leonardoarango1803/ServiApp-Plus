package pe.gestion.precios.campanas;

import pe.gestion.compartido.api.SedeConsulta;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.PromocionesVenta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.precios.datos.Campana;
import pe.gestion.precios.datos.RepositoriosPrecios.CuponRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.PromocionRepositorio;
import pe.gestion.ventas.VentasApi;
import pe.gestion.ventas.VentasApi.LineaVendida;

/**
 * Resultados de una campaña desde su inicio hasta hoy o su fin, en sus canales: las líneas de las ventas no anuladas
 * con una promoción o el cupón de la campaña, o de sus productos destacados. Se comparan con un período base de igual
 * duración justo antes del inicio, con los mismos productos (los destacados y los vendidos en la campaña).
 */
@Service
public class ResultadosCampanaServicio {

    public record Cifras(BigDecimal unidades, BigDecimal bruto, BigDecimal descuento, BigDecimal neto,
                         BigDecimal costo, BigDecimal margen) {
        static final Cifras CERO = new Cifras(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);

        Cifras mas(BigDecimal cantidad, BigDecimal b, BigDecimal d, BigDecimal c) {
            BigDecimal n = neto.add(b.subtract(d));
            BigDecimal co = costo.add(c);
            return new Cifras(unidades.add(cantidad), bruto.add(b), descuento.add(d), n, co, n.subtract(co));
        }
    }

    /** {@code variacion*}: porcentaje frente al período base; nulo si el período base no vendió. */
    public record Resultados(UUID campanaId, String codigo, String estado, List<String> canales, LocalDate desde,
                             LocalDate hasta, Cifras total, Map<String, Cifras> porCanal, LocalDate baseDesde,
                             LocalDate baseHasta, Cifras base, Map<String, Cifras> basePorCanal,
                             BigDecimal variacionUnidades, BigDecimal variacionNeto) {}

    private final SedeConsulta sedes;
    private final CampanasServicio campanas;
    private final PromocionRepositorio promociones;
    private final CuponRepositorio cupones;
    private final VentasApi ventas;
    private final InventarioApi inventario;

    ResultadosCampanaServicio(CampanasServicio campanas, PromocionRepositorio promociones, CuponRepositorio cupones,
                              VentasApi ventas, InventarioApi inventario, SedeConsulta sedes) {
        this.sedes = sedes;
        this.campanas = campanas;
        this.promociones = promociones;
        this.cupones = cupones;
        this.ventas = ventas;
        this.inventario = inventario;
    }

    @Transactional(readOnly = true)
    public Resultados resultados(UUID id, String canal) {
        Campana c = campanas.entidad(id);
        LocalDate hoy = Fechas.hoy();
        List<String> canales = new ArrayList<>(c.getCanales().isEmpty() ? PromocionesVenta.CANALES : c.getCanales());
        if (canal != null && !canal.isBlank()) {
            String x = canal.trim().toUpperCase();
            if (!PromocionesVenta.CANALES.contains(x)) {
                throw ErrorNegocio.validacion("canal", "El canal es MOSTRADOR, WHATSAPP o WEB");
            }
            canales.retainAll(List.of(x));
        }
        LocalDate desde = c.getDesde();
        LocalDate hasta = c.getHasta().isBefore(hoy) ? c.getHasta() : hoy;
        if (hasta.isBefore(desde)) hasta = desde;
        long dias = ChronoUnit.DAYS.between(desde, hasta) + 1;
        LocalDate baseHasta = desde.minusDays(1);
        LocalDate baseDesde = baseHasta.minusDays(dias - 1);

        Set<UUID> promos = new HashSet<>();
        promociones.findByCampanaIdOrderByNombreAsc(id).forEach(p -> promos.add(p.getId()));
        Set<UUID> cupos = new HashSet<>();
        cupones.findByCampanaIdOrderByCodigoAsc(id).forEach(x -> cupos.add(x.getId()));
        Set<UUID> productos = campanas.productosDestacados(c);
        // Con un usuario limitado, solo las ventas de sus sedes; sin usuario, todas.
        Visibles visibles = new Visibles(sedes.paraConsulta(null));

        List<LineaVendida> enCampana = canales.isEmpty() || desde.isAfter(hoy) ? List.of()
                : ventas.lineasVendidas(desde, hasta, null, null, canales).stream()
                .filter(visibles::incluye)
                .filter(l -> promos.contains(l.promocionId()) || cupos.contains(l.cuponId())
                        || productos.contains(l.productoId()))
                .toList();
        Set<UUID> comparables = new HashSet<>(productos);
        enCampana.forEach(l -> comparables.add(l.productoId()));
        List<LineaVendida> enBase = canales.isEmpty() || comparables.isEmpty() ? List.of()
                : ventas.lineasVendidas(baseDesde, baseHasta, null, comparables, canales).stream()
                .filter(visibles::incluye).toList();

        Map<String, Cifras> porCanal = sumar(enCampana);
        Map<String, Cifras> basePorCanal = sumar(enBase);
        Cifras total = total(porCanal);
        Cifras base = total(basePorCanal);
        return new Resultados(c.getId(), c.getCodigo(), c.estado(hoy), canales, desde, hasta, total, porCanal,
                baseDesde, baseHasta, base, basePorCanal, variacion(total.unidades(), base.unidades()),
                variacion(total.neto(), base.neto()));
    }

    /** Cifras por canal, con el costo de la salida del kárdex repartido entre las líneas del producto en la venta. */
    private Map<String, Cifras> sumar(List<LineaVendida> lineas) {
        Map<UUID, Map<UUID, BigDecimal>> costos = lineas.isEmpty() ? Map.of() : inventario.costosDeSalida(
                lineas.stream().map(LineaVendida::movimientoId).filter(Objects::nonNull).distinct().toList());
        Map<String, BigDecimal> cantidades = new HashMap<>();
        lineas.forEach(l -> cantidades.merge(l.ventaId() + "/" + l.productoId(), l.cantidad(), BigDecimal::add));
        Map<String, Cifras> r = new LinkedHashMap<>();
        for (LineaVendida l : lineas) {
            BigDecimal costoMovimiento = l.movimientoId() == null ? null
                    : costos.getOrDefault(l.movimientoId(), Map.of()).get(l.productoId());
            BigDecimal costo = BigDecimal.ZERO;
            if (costoMovimiento != null) {
                costo = costoMovimiento.multiply(l.cantidad())
                        .divide(cantidades.get(l.ventaId() + "/" + l.productoId()), 2, RoundingMode.HALF_UP);
            }
            r.merge(l.canal(), Cifras.CERO.mas(l.cantidad(), l.bruto(), l.descuento().add(l.cuponProrrateado()),
                    costo), (a, b) -> a.mas(b.unidades(), b.bruto(), b.descuento(), b.costo()));
        }
        return r;
    }

    private static Cifras total(Map<String, Cifras> porCanal) {
        Cifras t = Cifras.CERO;
        for (Cifras x : porCanal.values()) t = t.mas(x.unidades(), x.bruto(), x.descuento(), x.costo());
        return t;
    }

    static BigDecimal variacion(BigDecimal actual, BigDecimal base) {
        if (base.signum() == 0) return null;
        return actual.subtract(base).multiply(BigDecimal.valueOf(100)).divide(base, 1, RoundingMode.HALF_UP);
    }

    private record Visibles(java.util.Optional<Set<UUID>> sedes) {
        boolean incluye(LineaVendida l) {
            return sedes.map(v -> v.contains(l.sedeId())).orElse(true);
        }
    }
}
