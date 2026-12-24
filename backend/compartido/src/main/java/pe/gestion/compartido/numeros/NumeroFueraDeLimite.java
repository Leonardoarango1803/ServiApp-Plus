package pe.gestion.compartido.numeros;

/**
 * Número que no cabe en el límite de {@link NumerosAcotados}. Extiende {@link NumberFormatException} para que los
 * {@code catch} de números inválidos lo atrapen sin cambios. El mensaje es fijo y nunca incluye el valor recibido.
 */
public class NumeroFueraDeLimite extends NumberFormatException {

    /** Texto fijo del error, para la respuesta y los errores de línea. */
    public static final String MENSAJE = "El número excede el límite de " + NumerosAcotados.MAXIMA_PRECISION
            + " dígitos o " + NumerosAcotados.MAXIMA_ESCALA + " decimales, o no es menor que 10000000000";

    public NumeroFueraDeLimite() {
        super(MENSAJE);
    }
}
