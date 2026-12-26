package pe.gestion.inventario.servicio;

import java.math.BigDecimal;

/**
 * Decimales que se guardan de una cantidad y de un costo del inventario. Con más, la base guardaría otro valor sin
 * avisar: se rechazan en la línea (#23 y cambio no-redondear-cantidades-del-inventario). Los ceros finales no cuentan.
 */
final class DecimalesInventario {

    static final int CANTIDAD = 3;
    static final int COSTO = MotorInventario.ESCALA_COSTO;

    private DecimalesInventario() {}

    static boolean sobran(BigDecimal v, int decimales) {
        return v != null && v.stripTrailingZeros().scale() > decimales;
    }

    static String maximo(int decimales) {
        return "Máximo " + decimales + " decimales";
    }

    /**
     * Error de una cantidad ya convertida a unidades del producto, o nulo si cabe. Con presentación dice la cantidad
     * convertida, porque la escrita puede tener pocos decimales (D2).
     */
    static String errorCantidad(BigDecimal convertida, boolean conPresentacion) {
        if (!sobran(convertida, CANTIDAD)) {
            return null;
        }
        String valor = conPresentacion ? legible(convertida) : null;
        return valor != null
                ? "Son " + valor + " unidades del producto: máximo " + CANTIDAD + " decimales"
                : maximo(CANTIDAD);
    }

    /** Decimales hasta los que se muestra un número en un mensaje; con más (1E-100000000) se omite. */
    private static final int MOSTRAR_HASTA = 20;

    /**
     * El número para un mensaje, o nulo si tiene demasiados decimales: escribirlo entero podría ocupar cientos de
     * megabytes, porque la escala la manda el cliente.
     */
    static String legible(BigDecimal v) {
        BigDecimal x = v.stripTrailingZeros();
        return x.scale() > MOSTRAR_HASTA || x.precision() - x.scale() > MOSTRAR_HASTA ? null : x.toPlainString();
    }
}
