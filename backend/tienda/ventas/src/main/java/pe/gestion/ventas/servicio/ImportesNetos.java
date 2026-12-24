package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import pe.gestion.ventas.datos.Venta;
import pe.gestion.ventas.datos.VentaDetalle;

/**
 * Importe final de cada línea de una venta: su subtotal (con su propio descuento) menos su parte del cupón y de
 * cualquier otro descuento de la venta, repartidos con {@link Prorrateo} (el residuo va a la línea mayor). La suma de
 * las líneas más el cargo de envío es exactamente el total de la venta. Las devoluciones usan el mismo importe neto.
 */
final class ImportesNetos {

    private ImportesNetos() {}

    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    /** Importes netos en el orden de {@code lineas}, que deben ser todas las de la venta ordenadas por id. */
    static List<BigDecimal> deLineas(Venta v, List<VentaDetalle.Linea> lineas) {
        List<BigDecimal> subtotales = lineas.stream().map(l -> dinero(l.getSubtotal())).toList();
        BigDecimal suma = subtotales.stream().reduce(CERO, BigDecimal::add);
        // Lo que separa la suma de las líneas (más el envío) del total: el cupón y cualquier descuento de la venta.
        BigDecimal global = suma.add(envio(v)).subtract(dinero(v.getTotal()));
        List<BigDecimal> partes = Prorrateo.repartir(global, subtotales);
        List<BigDecimal> netos = new ArrayList<>();
        for (int i = 0; i < subtotales.size(); i++) {
            netos.add(dinero(subtotales.get(i).subtract(partes.get(i))));
        }
        return netos;
    }

    static BigDecimal envio(Venta v) {
        return v.getCargoEnvio() == null ? CERO : dinero(v.getCargoEnvio());
    }

    /**
     * Importe devuelto de {@code cantidad} unidades de una línea: el importe neto unitario por la cantidad, redondeado.
     * Si con ella se devuelve todo lo que quedaba de la línea, es lo que falta de su importe neto, para que la línea
     * completa sume exactamente su neto.
     */
    static BigDecimal devuelto(BigDecimal neto, BigDecimal vendida, BigDecimal yaDevuelta, BigDecimal importeYaDevuelto,
                               BigDecimal cantidad) {
        BigDecimal resto = dinero(neto.subtract(importeYaDevuelto));
        if (yaDevuelta.add(cantidad).compareTo(vendida) >= 0) {
            return resto;
        }
        BigDecimal parte = neto.multiply(cantidad).divide(vendida, 2, RoundingMode.HALF_UP);
        return parte.min(resto).max(CERO);
    }

    static BigDecimal dinero(BigDecimal v) {
        return v == null ? CERO : v.setScale(2, RoundingMode.HALF_UP);
    }
}
