package pe.gestion.compartido.numeros;

import java.math.BigDecimal;

/**
 * Límite común de los números decimales que llegan de un cliente: hasta {@value #MAXIMA_PRECISION} dígitos
 * significativos, una escala entre -{@value #MAXIMA_ESCALA} y {@value #MAXIMA_ESCALA}, un texto de hasta
 * {@value #MAXIMO_TEXTO} caracteres y un valor absoluto menor que {@link #MAXIMO_VALOR}, el mayor que cabe en todas
 * las columnas de dinero y cantidad. Los servicios pueden fijar máximos menores para sus campos.
 *
 * <p>{@code 1E+999999999} se lee en tiempo constante, pero un {@code setScale(2)} o una cuenta posterior arma un entero
 * de mil millones de dígitos. El límite lo rechaza antes. Lo aplican el {@code ObjectMapper} de la aplicación (ver
 * {@link ConfiguracionNumeros}), los parámetros de Spring MVC y los textos que el sistema convierte en número con
 * {@link #leer(String)}. Un {@code new ObjectMapper()} creado a mano no lo aplica: no debe leer cuerpos de clientes.
 */
public final class NumerosAcotados {

    /** Dígitos significativos admitidos. */
    public static final int MAXIMA_PRECISION = 30;
    /** Escala admitida, en valor absoluto. */
    public static final int MAXIMA_ESCALA = 30;
    /** Caracteres admitidos en el texto de un número. */
    public static final int MAXIMO_TEXTO = 100;
    /** Tope del valor absoluto, excluido: 10 000 000 000. */
    public static final BigDecimal MAXIMO_VALOR = new BigDecimal("10000000000");

    private NumerosAcotados() {}

    /**
     * Si el número cabe en el límite; un nulo cabe. El valor se compara después de la precisión y la escala, cuando el
     * número ya está acotado y compararlo no cuesta.
     */
    public static boolean admite(BigDecimal v) {
        return v == null || (v.precision() <= MAXIMA_PRECISION && Math.abs((long) v.scale()) <= MAXIMA_ESCALA
                && v.abs().compareTo(MAXIMO_VALOR) < 0);
    }

    /**
     * El texto convertido en decimal, sin espacios alrededor.
     *
     * @throws NumeroFueraDeLimite si el texto es largo o el número no cabe en el límite
     * @throws NumberFormatException si el texto es nulo o no es un número
     */
    public static BigDecimal leer(String texto) {
        if (texto == null) {
            throw new NumberFormatException("Falta el número");
        }
        String t = texto.trim();
        if (t.length() > MAXIMO_TEXTO) {
            throw new NumeroFueraDeLimite();
        }
        BigDecimal v = new BigDecimal(t);
        if (!admite(v)) {
            throw new NumeroFueraDeLimite();
        }
        return v;
    }
}
