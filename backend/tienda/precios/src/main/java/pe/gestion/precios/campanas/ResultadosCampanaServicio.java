package pe.gestion.precios.campanas;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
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

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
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

    /**
     * {@code costo} y {@code margen} suman solo las líneas con costo; quedan vacíos si nada de lo vendido lo tiene, y
     * en 0 si no se vendió nada. {@code unidadesSinCosto} y {@code netoSinCosto}: lo vendido sin costo.
     */
    public record Cifras(BigDecimal unidades, BigDecimal bruto, BigDecimal descuento, BigDecimal neto,
                         BigDecimal costo, BigDecimal margen, BigDecimal unidadesSinCosto, BigDecimal netoSinCosto) {}

    /** Un producto vendido sin costo en la campaña: sus unidades y su venta neta sin costo. */
    public record ProductoSinCosto(UUID productoId, String codigo, String nombre, BigDecimal unidades,
                                   BigDecimal neto) {}

    /**
     * {@code variacion*}: porcentaje frente al período base; nulo si el período base no vendió.
     * {@code productosSinCosto}: los vendidos sin costo en la campaña, que no suman en el margen.
     */
    public record Resultados(UUID campanaId, String codigo, String estado, List<String> canales, LocalDate desde,
                             LocalDate hasta, Cifras total, Map<String, Cifras> porCanal, LocalDate baseDesde,
                             LocalDate baseHasta, Cifras base, Map<String, Cifras> basePorCanal,
                             BigDecimal variacionUnidades, BigDecimal variacionNeto,
                             List<ProductoSinCosto> productosSinCosto) {}

    /** Acumulador de cifras: el margen suma solo las líneas con costo (cambio margen-ventas-sin-costo). */
    private static final class Suma {
        BigDecimal unidades = BigDecimal.ZERO, bruto = BigDecimal.ZERO, descuento = BigDecimal.ZERO,
                costo = BigDecimal.ZERO, margen = BigDecimal.ZERO, unidadesSinCosto = BigDecimal.ZERO,
                netoSinCosto = BigDecimal.ZERO;
        boolean conCosto, sinCosto;

        /** Una línea; {@code c} nulo = sin costo. */
        void sumar(BigDecimal cantidad, BigDecimal b, BigDecimal d, BigDecimal c) {
            unidades = unidades.add(cantidad);
            bruto = bruto.add(b);
            descuento = descuento.add(d);
            if (c == null) {
                sinCosto = true;
                unidadesSinCosto = unidadesSinCosto.add(cantidad);
                netoSinCosto = netoSinCosto.add(b.subtract(d));
            } else {
                conCosto = true;
                costo = costo.add(c);
                margen = margen.add(b.subtract(d).subtract(c));
            }
        }

        void sumar(Suma s) {
            unidades = unidades.add(s.unidades);
            bruto = bruto.add(s.bruto);
            descuento = descuento.add(s.descuento);
            costo = costo.add(s.costo);
            margen = margen.add(s.margen);
            unidadesSinCosto = unidadesSinCosto.add(s.unidadesSinCosto);
            netoSinCosto = netoSinCosto.add(s.netoSinCosto);
            conCosto |= s.conCosto;
            sinCosto |= s.sinCosto;
        }

        Cifras cifras() {
            boolean vacio = sinCosto && !conCosto;
            return new Cifras(unidades, bruto, descuento, bruto.subtract(descuento), vacio ? null : costo,
                    vacio ? null : margen, unidadesSinCosto, netoSinCosto);
        }
    }

    private final CampanasServicio campanas;
    private final PromocionRepositorio promociones;
    private final CuponRepositorio cupones;
    private final VentasApi ventas;
    private final InventarioApi inventario;
    private final CatalogoApi catalogo;

    ResultadosCampanaServicio(CampanasServicio campanas, PromocionRepositorio promociones, CuponRepositorio cupones,
                              VentasApi ventas, InventarioApi inventario, CatalogoApi catalogo) {
        this.catalogo = catalogo;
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

        List<LineaVendida> enCampana = canales.isEmpty() || desde.isAfter(hoy) ? List.of()
                : ventas.lineasVendidas(desde, hasta, null, null, canales).stream()
                .filter(l -> promos.contains(l.promocionId()) || cupos.contains(l.cuponId())
                        || productos.contains(l.productoId()))
                .toList();
        Set<UUID> comparables = new HashSet<>(productos);
        enCampana.forEach(l -> comparables.add(l.productoId()));
        List<LineaVendida> enBase = canales.isEmpty() || comparables.isEmpty() ? List.of()
                : ventas.lineasVendidas(baseDesde, baseHasta, null, comparables, canales);

        Map<String, Suma> porCanal = new LinkedHashMap<>();
        Map<UUID, Suma> sinCosto = new LinkedHashMap<>();
        sumar(enCampana, porCanal, sinCosto);
        Map<String, Suma> basePorCanal = new LinkedHashMap<>();
        sumar(enBase, basePorCanal, new HashMap<>());
        Cifras total = total(porCanal);
        Cifras base = total(basePorCanal);
        return new Resultados(c.getId(), c.getCodigo(), c.estado(hoy), canales, desde, hasta, total,
                cifras(porCanal), baseDesde, baseHasta, base, cifras(basePorCanal),
                variacion(total.unidades(), base.unidades()), variacion(total.neto(), base.neto()),
                productosSinCosto(sinCosto));
    }

    /**
     * Suma las líneas por canal, con el costo de la salida del kárdex repartido entre las líneas del producto en la
     * venta. Una línea sin movimiento, cuyo producto salió con costo 0 o cuya parte del costo se redondea a 0, no
     * tiene costo (D1): se suma aparte, por canal y por producto en {@code sinCosto}.
     */
    private void sumar(List<LineaVendida> lineas, Map<String, Suma> porCanal, Map<UUID, Suma> sinCosto) {
        Map<UUID, Map<UUID, BigDecimal>> costos = lineas.isEmpty() ? Map.of() : inventario.costosDeSalida(
                lineas.stream().map(LineaVendida::movimientoId).filter(Objects::nonNull).distinct().toList());
        Map<String, BigDecimal> cantidades = new HashMap<>();
        lineas.forEach(l -> cantidades.merge(l.ventaId() + "/" + l.productoId(), l.cantidad(), BigDecimal::add));
        for (LineaVendida l : lineas) {
            BigDecimal costoMovimiento = l.movimientoId() == null ? null
                    : costos.getOrDefault(l.movimientoId(), Map.of()).get(l.productoId());
            BigDecimal costo = null;
            if (costoMovimiento != null && costoMovimiento.signum() != 0) {
                costo = costoMovimiento.multiply(l.cantidad())
                        .divide(cantidades.get(l.ventaId() + "/" + l.productoId()), 2, RoundingMode.HALF_UP);
                // Un costo que al repartirse queda en 0 tampoco es un costo: su venta no puede ir entera al margen.
                if (costo.signum() == 0) costo = null;
            }
            BigDecimal descuento = l.descuento().add(l.cuponProrrateado());
            porCanal.computeIfAbsent(l.canal(), k -> new Suma()).sumar(l.cantidad(), l.bruto(), descuento, costo);
            if (costo == null) {
                sinCosto.computeIfAbsent(l.productoId(), k -> new Suma()).sumar(l.cantidad(), l.bruto(), descuento,
                        null);
            }
        }
    }

    private static Map<String, Cifras> cifras(Map<String, Suma> porCanal) {
        Map<String, Cifras> r = new LinkedHashMap<>();
        porCanal.forEach((canal, s) -> r.put(canal, s.cifras()));
        return r;
    }

    private static Cifras total(Map<String, Suma> porCanal) {
        Suma t = new Suma();
        porCanal.values().forEach(t::sumar);
        return t.cifras();
    }

    /** Los productos vendidos sin costo, por código. */
    private List<ProductoSinCosto> productosSinCosto(Map<UUID, Suma> sinCosto) {
        if (sinCosto.isEmpty()) return List.of();
        Map<UUID, ProductoInfo> productos = catalogo.productos(sinCosto.keySet());
        List<ProductoSinCosto> r = new ArrayList<>();
        sinCosto.forEach((id, s) -> {
            ProductoInfo p = productos.get(id);
            r.add(new ProductoSinCosto(id, p == null ? null : p.codigo(), p == null ? null : p.nombre(),
                    s.unidadesSinCosto, s.netoSinCosto));
        });
        r.sort(Comparator.comparing(ProductoSinCosto::codigo, Comparator.nullsLast(Comparator.naturalOrder())));
        return r;
    }

    static BigDecimal variacion(BigDecimal actual, BigDecimal base) {
        if (base.signum() == 0) return null;
        return actual.subtract(base).multiply(BigDecimal.valueOf(100)).divide(base, 1, RoundingMode.HALF_UP);
    }
}
