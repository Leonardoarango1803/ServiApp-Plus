package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Reparte un monto entre importes en proporción a cada uno, a 2 decimales y sin perder céntimos. */
public final class Prorrateo {

    private Prorrateo() {}

    /**
     * Parte de {@code monto} que corresponde a cada importe. El residuo de redondeo va al importe mayor (el primero si
     * empatan), así que la suma es exactamente el monto. Sin importes positivos, todo es 0.
     */
    public static List<BigDecimal> repartir(BigDecimal monto, List<BigDecimal> importes) {
        List<BigDecimal> partes = new ArrayList<>();
        BigDecimal total = importes.stream().map(i -> i.max(BigDecimal.ZERO)).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cero = BigDecimal.ZERO.setScale(2);
        if (monto == null || monto.signum() == 0 || total.signum() <= 0) {
            importes.forEach(i -> partes.add(cero));
            return partes;
        }
        int mayor = 0;
        BigDecimal suma = BigDecimal.ZERO;
        for (int i = 0; i < importes.size(); i++) {
            BigDecimal importe = importes.get(i).max(BigDecimal.ZERO);
            BigDecimal parte = monto.multiply(importe).divide(total, 2, RoundingMode.HALF_UP);
            partes.add(parte);
            suma = suma.add(parte);
            if (importe.compareTo(importes.get(mayor).max(BigDecimal.ZERO)) > 0) mayor = i;
        }
        BigDecimal residuo = monto.setScale(2, RoundingMode.HALF_UP).subtract(suma);
        partes.set(mayor, partes.get(mayor).add(residuo));
        return partes;
    }
}
