package pe.gestion.compartido.exportacion;

/**
 * Neutraliza fórmulas en los textos que se abren con una hoja de cálculo: un texto que empieza con {@code =},
 * {@code +}, {@code -}, {@code @}, tabulación o retorno de carro se escribe con un apóstrofo delante, para que Excel o
 * LibreOffice lo muestren como texto y no lo ejecuten. Solo para archivos que se abren con una hoja de cálculo; un
 * respaldo guarda siempre el valor exacto.
 */
public final class Neutralizar {

    /** Primeros caracteres que una hoja de cálculo interpreta como inicio de fórmula. */
    public static final String INICIOS = "=+-@\t\r";

    /** Expresión regular de PostgreSQL equivalente, para neutralizar en el {@code SELECT}. */
    public static final String REGEX_SQL = "^[-=+@\\t\\r]";

    private Neutralizar() {}

    public static String texto(String valor) {
        if (valor == null || valor.isEmpty()) return valor;
        return INICIOS.indexOf(valor.charAt(0)) >= 0 ? "'" + valor : valor;
    }
}
