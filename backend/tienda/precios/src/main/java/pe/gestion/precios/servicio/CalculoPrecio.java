package pe.gestion.precios.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;

/** Cálculos puros del precio sugerido y del margen sobre el costo. */
public final class CalculoPrecio {

    public static final String PROMEDIO = "PROMEDIO";
    public static final String ULTIMA_COMPRA = "ULTIMA_COMPRA";
    public static final Set<String> BASES = Set.of(PROMEDIO, ULTIMA_COMPRA);
    public static final String SIN_REDONDEO = "NINGUNO";
    public static final Set<String> REDONDEOS = Set.of("0.10", "0.50", "1.00", SIN_REDONDEO);
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private CalculoPrecio() {}

    /** Redondea hacia arriba al múltiplo indicado (0.10, 0.50, 1.00) o a céntimos si no hay redondeo. */
    public static BigDecimal redondearArriba(BigDecimal valor, String redondeo) {
        if (redondeo == null || SIN_REDONDEO.equals(redondeo)) {
            return valor.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal multiplo = new BigDecimal(redondeo);
        return valor.divide(multiplo, 0, RoundingMode.CEILING).multiply(multiplo).setScale(2, RoundingMode.UNNECESSARY);
    }

    /** costo × (1 + margen/100), redondeado hacia arriba; nulo si el costo no es positivo. */
    public static BigDecimal sugerido(BigDecimal costoBase, BigDecimal margen, String redondeo) {
        if (costoBase == null || costoBase.signum() <= 0) {
            return null;
        }
        BigDecimal factor = BigDecimal.ONE.add(margen.movePointLeft(2));
        return redondearArriba(costoBase.multiply(factor), redondeo);
    }

    /** (precio − costo) / costo × 100 con dos decimales; nulo si el costo no es positivo. */
    public static BigDecimal margen(BigDecimal precio, BigDecimal costo) {
        if (precio == null || costo == null || costo.signum() <= 0) {
            return null;
        }
        return precio.subtract(costo).multiply(CIEN).divide(costo, 2, RoundingMode.HALF_UP);
    }

    /** precio × (1 + porcentaje/100), redondeado hacia arriba. */
    public static BigDecimal conPorcentaje(BigDecimal precio, BigDecimal porcentaje, String redondeo) {
        BigDecimal factor = BigDecimal.ONE.add(porcentaje.movePointLeft(2));
        return redondearArriba(precio.multiply(factor), redondeo);
    }
}
