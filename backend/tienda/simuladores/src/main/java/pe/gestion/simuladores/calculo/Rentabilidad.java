package pe.gestion.simuladores.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Margen bruto de lo vendido agrupado por producto o categoría. Sin base de datos ni Spring. */
public final class Rentabilidad {

    public static final String MARGEN = "MARGEN";
    public static final String VENTA = "VENTA";
    public static final String UNIDADES = "UNIDADES";
    public static final String MARGEN_PORCENTAJE = "MARGEN_PORCENTAJE";
    public static final Set<String> ORDENES = Set.of(MARGEN, VENTA, UNIDADES, MARGEN_PORCENTAJE);
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    /** Grupo de una línea: producto o categoría; {@code id} nulo = "Sin categoría". */
    public record Grupo(UUID id, String codigo, String nombre) {}

    /** Una línea vendida con su costo de salida; {@code costo} nulo = sin costo. */
    public record Linea(Grupo grupo, BigDecimal unidades, BigDecimal bruto, BigDecimal descuento, BigDecimal cupon,
                        BigDecimal costo) {}

    /**
     * {@code costo} y {@code margen} suman solo las líneas con costo, y el margen sobre la venta se calcula contra la
     * venta neta con costo. Si nada de la fila tiene costo, costo, margen, porcentajes y participación quedan vacíos.
     * {@code unidadesSinCosto} y {@code ventaNetaSinCosto}: lo vendido sin costo.
     */
    public record Fila(int posicion, UUID id, String codigo, String nombre, BigDecimal unidades, BigDecimal ventaBruta,
                       BigDecimal descuentos, BigDecimal cupon, BigDecimal ventaNeta, BigDecimal costo,
                       BigDecimal margen, BigDecimal margenVenta, BigDecimal margenCosto, BigDecimal participacion,
                       BigDecimal unidadesSinCosto, BigDecimal ventaNetaSinCosto) {}

    /** Como {@link Fila}; sin ventas, costo y margen en 0. */
    public record Totales(BigDecimal unidades, BigDecimal ventaBruta, BigDecimal descuentos, BigDecimal cupon,
                          BigDecimal ventaNeta, BigDecimal costo, BigDecimal margen, BigDecimal margenVenta,
                          BigDecimal margenCosto, BigDecimal unidadesSinCosto, BigDecimal ventaNetaSinCosto) {}

    public record Resultado(List<Fila> filas, Totales totales) {}

    private Rentabilidad() {}

    /** Porcentaje a 2 decimales, o nulo si el divisor es 0. */
    public static BigDecimal porcentaje(BigDecimal parte, BigDecimal total) {
        if (total == null || total.signum() == 0) return null;
        return parte.multiply(CIEN).divide(total, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal unidades(BigDecimal v) {
        BigDecimal u = v.stripTrailingZeros();
        return u.scale() < 0 ? u.setScale(0) : u;
    }

    private static BigDecimal dinero(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    private static final class Suma {
        BigDecimal unidades = BigDecimal.ZERO, bruto = BigDecimal.ZERO, descuento = BigDecimal.ZERO,
                cupon = BigDecimal.ZERO, costo = BigDecimal.ZERO, unidadesSinCosto = BigDecimal.ZERO,
                netaSinCosto = BigDecimal.ZERO;
        boolean conCosto, sinCosto;

        void sumar(Linea l) {
            unidades = unidades.add(l.unidades());
            bruto = bruto.add(l.bruto());
            descuento = descuento.add(l.descuento());
            cupon = cupon.add(l.cupon());
            if (l.costo() == null) {
                sinCosto = true;
                unidadesSinCosto = unidadesSinCosto.add(l.unidades());
                netaSinCosto = netaSinCosto.add(l.bruto().subtract(l.descuento()).subtract(l.cupon()));
            } else {
                conCosto = true;
                costo = costo.add(l.costo());
            }
        }

        BigDecimal neta() { return bruto.subtract(descuento).subtract(cupon); }
        /** Sin margen si lo vendido no tiene ningún costo. */
        boolean vacia() { return sinCosto && !conCosto; }
        BigDecimal netaConCosto() { return neta().subtract(netaSinCosto); }
        BigDecimal costo() { return vacia() ? null : dinero(costo); }
        BigDecimal margen() { return vacia() ? null : netaConCosto().subtract(dinero(costo)); }
        BigDecimal margenVenta() { return vacia() ? null : porcentaje(margen(), netaConCosto()); }
        BigDecimal margenCosto() { return vacia() ? null : porcentaje(margen(), dinero(costo)); }
    }

    public static Resultado calcular(List<Linea> lineas, String orden) {
        Map<Grupo, Suma> grupos = new LinkedHashMap<>();
        Suma total = new Suma();
        for (Linea l : lineas) {
            grupos.computeIfAbsent(l.grupo(), g -> new Suma()).sumar(l);
            total.sumar(l);
        }
        BigDecimal margenTotal = total.margen();
        List<Fila> filas = new ArrayList<>();
        grupos.forEach((g, s) -> filas.add(new Fila(0, g.id(), g.codigo(), g.nombre(), unidades(s.unidades),
                dinero(s.bruto), dinero(s.descuento), dinero(s.cupon), dinero(s.neta()), s.costo(), dinero(s.margen()),
                s.margenVenta(), s.margenCosto(), s.vacia() ? null : porcentaje(s.margen(), margenTotal),
                unidades(s.unidadesSinCosto), dinero(s.netaSinCosto))));
        // Una fila sin margen va al final al ordenar por margen o por margen sobre la venta.
        Function<Fila, BigDecimal> clave = switch (orden == null ? MARGEN : orden) {
            case VENTA -> Fila::ventaNeta;
            case UNIDADES -> Fila::unidades;
            case MARGEN_PORCENTAJE -> Fila::margenVenta;
            default -> Fila::margen;
        };
        filas.sort(Comparator.comparing(clave, Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder()))
                .thenComparing(f -> Objects.requireNonNullElse(f.nombre(), "")));
        List<Fila> numeradas = new ArrayList<>();
        for (int i = 0; i < filas.size(); i++) {
            Fila f = filas.get(i);
            numeradas.add(new Fila(i + 1, f.id(), f.codigo(), f.nombre(), f.unidades(), f.ventaBruta(), f.descuentos(),
                    f.cupon(), f.ventaNeta(), f.costo(), f.margen(), f.margenVenta(), f.margenCosto(), f.participacion(),
                    f.unidadesSinCosto(), f.ventaNetaSinCosto()));
        }
        Totales t = new Totales(unidades(total.unidades), dinero(total.bruto), dinero(total.descuento), dinero(total.cupon),
                dinero(total.neta()), total.costo(), dinero(margenTotal), total.margenVenta(), total.margenCosto(),
                unidades(total.unidadesSinCosto), dinero(total.netaSinCosto));
        return new Resultado(numeradas, t);
    }
}
