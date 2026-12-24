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

    /** Una línea vendida con su costo de salida. */
    public record Linea(Grupo grupo, BigDecimal unidades, BigDecimal bruto, BigDecimal descuento, BigDecimal cupon,
                        BigDecimal costo) {}

    public record Fila(int posicion, UUID id, String codigo, String nombre, BigDecimal unidades, BigDecimal ventaBruta,
                       BigDecimal descuentos, BigDecimal cupon, BigDecimal ventaNeta, BigDecimal costo,
                       BigDecimal margen, BigDecimal margenVenta, BigDecimal margenCosto, BigDecimal participacion) {}

    public record Totales(BigDecimal unidades, BigDecimal ventaBruta, BigDecimal descuentos, BigDecimal cupon,
                          BigDecimal ventaNeta, BigDecimal costo, BigDecimal margen, BigDecimal margenVenta,
                          BigDecimal margenCosto) {}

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
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static final class Suma {
        BigDecimal unidades = BigDecimal.ZERO, bruto = BigDecimal.ZERO, descuento = BigDecimal.ZERO,
                cupon = BigDecimal.ZERO, costo = BigDecimal.ZERO;

        void sumar(Linea l) {
            unidades = unidades.add(l.unidades());
            bruto = bruto.add(l.bruto());
            descuento = descuento.add(l.descuento());
            cupon = cupon.add(l.cupon());
            costo = costo.add(l.costo());
        }

        BigDecimal neta() { return bruto.subtract(descuento).subtract(cupon); }
        BigDecimal margen() { return neta().subtract(dinero(costo)); }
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
        grupos.forEach((g, s) -> filas.add(new Fila(0, g.id(), g.codigo(), g.nombre(), unidades(s.unidades), dinero(s.bruto),
                dinero(s.descuento), dinero(s.cupon), dinero(s.neta()), dinero(s.costo), dinero(s.margen()),
                porcentaje(s.margen(), s.neta()), porcentaje(s.margen(), dinero(s.costo)),
                porcentaje(s.margen(), margenTotal))));
        Function<Fila, BigDecimal> clave = switch (orden == null ? MARGEN : orden) {
            case VENTA -> Fila::ventaNeta;
            case UNIDADES -> Fila::unidades;
            case MARGEN_PORCENTAJE -> f -> f.margenVenta() == null ? BigDecimal.valueOf(Long.MIN_VALUE) : f.margenVenta();
            default -> Fila::margen;
        };
        filas.sort(Comparator.comparing(clave, Comparator.reverseOrder())
                .thenComparing(f -> Objects.requireNonNullElse(f.nombre(), "")));
        List<Fila> numeradas = new ArrayList<>();
        for (int i = 0; i < filas.size(); i++) {
            Fila f = filas.get(i);
            numeradas.add(new Fila(i + 1, f.id(), f.codigo(), f.nombre(), f.unidades(), f.ventaBruta(), f.descuentos(),
                    f.cupon(), f.ventaNeta(), f.costo(), f.margen(), f.margenVenta(), f.margenCosto(), f.participacion()));
        }
        Totales t = new Totales(unidades(total.unidades), dinero(total.bruto), dinero(total.descuento), dinero(total.cupon),
                dinero(total.neta()), dinero(total.costo), dinero(margenTotal), porcentaje(margenTotal, total.neta()),
                porcentaje(margenTotal, dinero(total.costo)));
        return new Resultado(numeradas, t);
    }
}
