package pe.gestion.simuladores.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/** Estima unidades, descuento y margen de una promoción con y sin ella. Sin base de datos ni Spring. */
public final class SimuladorPromocion {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    /**
     * Un producto alcanzado: unidades vendidas en el período base y cantidad de cada línea vendida (para el NxM y
     * las escalas). {@code costo} nulo = sin costo.
     */
    public record Producto(UUID id, String codigo, String nombre, BigDecimal precio, BigDecimal costo,
                           BigDecimal unidadesBase, List<BigDecimal> cantidadesLineas) {}

    /** Un lado de la comparación; {@code costo} y {@code margen} nulos si el producto no tiene costo. */
    public record Escenario(BigDecimal unidades, BigDecimal ventaBruta, BigDecimal descuento, BigDecimal ventaNeta,
                            BigDecimal costo, BigDecimal margen) {}

    public record ProductoSimulado(UUID id, String codigo, String nombre, BigDecimal precio, BigDecimal costo,
                                   boolean sinHistorialVentas, boolean sinCosto, BigDecimal descuentoPorUnidad,
                                   Escenario sinPromocion, Escenario conPromocion, BigDecimal diferenciaMargen,
                                   BigDecimal aumentoEquilibrio, boolean sinEquilibrio) {}

    public record Total(Escenario sinPromocion, Escenario conPromocion, BigDecimal diferenciaMargen,
                        BigDecimal aumentoEquilibrio, boolean sinEquilibrio) {}

    public record Resultado(int diasBase, int diasPromocion, BigDecimal aumento, List<ProductoSimulado> productos,
                            Total total) {}

    private SimuladorPromocion() {}

    /** Días entre {@code desde} y {@code hasta} (inclusive) en que la promoción rige. */
    public static int diasQueRige(LocalDate desde, LocalDate hasta, Predicate<LocalDate> rige) {
        int dias = 0;
        for (LocalDate f = desde; !f.isAfter(hasta); f = f.plusDays(1)) {
            if (rige.test(f)) dias++;
        }
        return dias;
    }

    static BigDecimal dinero(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    /** Aumento de equilibrio en %: margen por unidad sin promoción / con promoción − 1. Nulo si no se compensa. */
    static BigDecimal equilibrio(BigDecimal margenSin, BigDecimal margenCon) {
        if (margenSin == null || margenCon == null || margenCon.signum() <= 0) return null;
        return margenSin.divide(margenCon, 8, RoundingMode.HALF_UP).subtract(BigDecimal.ONE).multiply(CIEN)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private static Escenario escenario(BigDecimal unidades, BigDecimal precio, BigDecimal descuentoUnidad,
                                       BigDecimal costo) {
        BigDecimal bruta = unidades.multiply(precio);
        BigDecimal descuento = unidades.multiply(descuentoUnidad);
        BigDecimal neta = bruta.subtract(descuento);
        BigDecimal costoTotal = costo == null ? null : unidades.multiply(costo);
        return new Escenario(unidades, dinero(bruta), dinero(descuento), dinero(neta), dinero(costoTotal),
                costoTotal == null ? null : dinero(neta).subtract(dinero(costoTotal)));
    }

    /**
     * @param descuento descuento de la promoción para una línea (cantidad, precio)
     * @param aumento   aumento de ventas esperado en %
     */
    public static Resultado simular(List<Producto> productos, int diasBase, int diasPromocion, BigDecimal aumento,
                                    BiFunction<BigDecimal, BigDecimal, BigDecimal> descuento) {
        BigDecimal factor = BigDecimal.ONE.add(aumento.divide(CIEN, 8, RoundingMode.HALF_UP));
        List<ProductoSimulado> resultado = new ArrayList<>();
        BigDecimal[] sin = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO};
        BigDecimal[] con = sin.clone();
        BigDecimal margenUnitarioConPonderado = BigDecimal.ZERO;
        boolean algunCosto = false;
        for (Producto p : productos) {
            BigDecimal unidadesLineas = p.cantidadesLineas().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal descuentoLineas = p.cantidadesLineas().stream().map(c -> descuento.apply(c, p.precio()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal porUnidad = unidadesLineas.signum() == 0 ? BigDecimal.ZERO
                    : descuentoLineas.divide(unidadesLineas, 4, RoundingMode.HALF_UP);
            BigDecimal unidadesSin = diasBase == 0 ? BigDecimal.ZERO : p.unidadesBase()
                    .multiply(BigDecimal.valueOf(diasPromocion)).divide(BigDecimal.valueOf(diasBase), 2, RoundingMode.HALF_UP);
            BigDecimal unidadesCon = unidadesSin.multiply(factor).setScale(2, RoundingMode.HALF_UP);
            Escenario s = escenario(unidadesSin, p.precio(), BigDecimal.ZERO, p.costo());
            Escenario c = escenario(unidadesCon, p.precio(), porUnidad, p.costo());
            BigDecimal margenSinU = p.costo() == null ? null : p.precio().subtract(p.costo());
            BigDecimal margenConU = p.costo() == null ? null : p.precio().subtract(p.costo()).subtract(porUnidad);
            BigDecimal eq = equilibrio(margenSinU, margenConU);
            resultado.add(new ProductoSimulado(p.id(), p.codigo(), p.nombre(), p.precio(), p.costo(),
                    p.unidadesBase().signum() == 0, p.costo() == null, dinero(porUnidad), s, c,
                    s.margen() == null ? null : c.margen().subtract(s.margen()), eq, p.costo() != null && eq == null));
            acumular(sin, s);
            acumular(con, c);
            if (p.costo() != null) {
                algunCosto = true;
                margenUnitarioConPonderado = margenUnitarioConPonderado.add(unidadesSin.multiply(margenConU));
            }
        }
        Escenario totalSin = total(sin, algunCosto);
        Escenario totalCon = total(con, algunCosto);
        BigDecimal eqTotal = null;
        if (algunCosto && margenUnitarioConPonderado.signum() > 0 && totalSin.margen() != null) {
            eqTotal = totalSin.margen().divide(margenUnitarioConPonderado, 8, RoundingMode.HALF_UP)
                    .subtract(BigDecimal.ONE).multiply(CIEN).setScale(2, RoundingMode.HALF_UP);
        }
        Total total = new Total(totalSin, totalCon, totalSin.margen() == null ? null
                : totalCon.margen().subtract(totalSin.margen()), eqTotal, algunCosto && eqTotal == null);
        return new Resultado(diasBase, diasPromocion, aumento.setScale(2, RoundingMode.HALF_UP), resultado, total);
    }

    /**
     * Cupo de la promoción: unidades con oferta (a lo sumo el cupo) y, si se agota, el día de la vigencia (1 = el
     * primero en que rige) y su fecha.
     */
    public record Cupo(BigDecimal cupo, BigDecimal unidadesEstimadas, BigDecimal unidadesConOferta, boolean agotado,
                       Integer diaAgotamiento, LocalDate fechaAgotamiento) {}

    public record ConCupo(Resultado resultado, Cupo cupo) {}

    /**
     * Limita las unidades con promoción al cupo: si las estimadas lo pasan, solo la parte {@code cupo / estimadas} de
     * cada producto lleva el descuento y el resto se vende a precio normal. El cupo se agota el día en que las
     * unidades acumuladas (a ritmo parejo) lo alcanzan.
     *
     * @param diasQueRige los días de la vigencia en que la promoción rige, en orden
     */
    public static ConCupo limitarCupo(Resultado r, BigDecimal cupo, List<LocalDate> diasQueRige) {
        BigDecimal estimadas = r.total().conPromocion().unidades();
        if (cupo == null || estimadas.compareTo(cupo) <= 0) {
            return new ConCupo(r, cupo == null ? null : new Cupo(cupo, estimadas, estimadas, false, null, null));
        }
        Resultado limitado = conDescuento(r, proporcionCupo(cupo, estimadas));
        int dias = diasQueRige.size();
        Integer dia = null;
        LocalDate fecha = null;
        if (dias > 0) {
            dia = cupo.multiply(BigDecimal.valueOf(dias)).divide(estimadas, 0, RoundingMode.CEILING).intValue();
            dia = Math.max(1, Math.min(dias, dia));
            fecha = diasQueRige.get(dia - 1);
        }
        return new ConCupo(limitado, new Cupo(cupo, estimadas, cupo, true, dia, fecha));
    }

    /** Parte de las unidades estimadas que lleva la oferta cuando el cupo se agota. */
    public static BigDecimal proporcionCupo(BigDecimal cupo, BigDecimal estimadas) {
        return cupo.divide(estimadas, 8, RoundingMode.HALF_UP);
    }

    /**
     * El mismo resultado con el descuento con promoción de cada producto multiplicado por {@code k}. El total suma los
     * productos, y su margen solo los que tienen costo. Sirve para el total y para cada canal (cambio
     * margen-ventas-sin-costo, D6).
     */
    public static Resultado conDescuento(Resultado r, BigDecimal k) {
        List<ProductoSimulado> productos = new ArrayList<>();
        BigDecimal[] con = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO};
        boolean algunCosto = false;
        for (ProductoSimulado p : r.productos()) {
            Escenario c = escalarDescuento(p.conPromocion(), k);
            productos.add(new ProductoSimulado(p.id(), p.codigo(), p.nombre(), p.precio(), p.costo(),
                    p.sinHistorialVentas(), p.sinCosto(), p.descuentoPorUnidad(), p.sinPromocion(), c,
                    p.sinPromocion().margen() == null ? null : c.margen().subtract(p.sinPromocion().margen()),
                    p.aumentoEquilibrio(), p.sinEquilibrio()));
            acumular(con, c);
            algunCosto |= c.costo() != null;
        }
        Escenario totalCon = total(con, algunCosto);
        Escenario totalSin = r.total().sinPromocion();
        Total total = new Total(totalSin, totalCon, totalSin.margen() == null ? null
                : totalCon.margen().subtract(totalSin.margen()), r.total().aumentoEquilibrio(),
                r.total().sinEquilibrio());
        return new Resultado(r.diasBase(), r.diasPromocion(), r.aumento(), productos, total);
    }

    /** El mismo escenario con el descuento multiplicado por {@code k}. */
    public static Escenario escalarDescuento(Escenario e, BigDecimal k) {
        BigDecimal descuento = dinero(e.descuento().multiply(k));
        BigDecimal neta = e.ventaBruta().subtract(descuento);
        return new Escenario(e.unidades(), e.ventaBruta(), descuento, neta, e.costo(),
                e.costo() == null ? null : neta.subtract(e.costo()));
    }

    private static void acumular(BigDecimal[] t, Escenario e) {
        t[0] = t[0].add(e.unidades());
        t[1] = t[1].add(e.ventaBruta());
        t[2] = t[2].add(e.descuento());
        t[3] = t[3].add(e.ventaNeta());
        if (e.costo() != null) {
            t[4] = t[4].add(e.costo());
            t[5] = t[5].add(e.margen());
        }
    }

    private static Escenario total(BigDecimal[] t, boolean conCosto) {
        return new Escenario(t[0], t[1], t[2], t[3], conCosto ? t[4] : null, conCosto ? t[5] : null);
    }
}
