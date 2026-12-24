package pe.gestion.compartido.persistencia;

import org.springframework.dao.NonTransientDataAccessException;

/**
 * La base rechazó un número porque no cabe en su columna (SQLState {@value #SQLSTATE}). No extiende
 * {@link org.springframework.dao.DataIntegrityViolationException} a propósito: los servicios que atrapan esa excepción
 * para responder su propio 409 no la ocultan, y {@code ManejadorErrores} la responde como 400 {@code VALIDACION}.
 */
public class NumeroNoCabeEnColumna extends NonTransientDataAccessException {

    /** SQLState de PostgreSQL {@code numeric_value_out_of_range}. */
    public static final String SQLSTATE = "22003";

    public NumeroNoCabeEnColumna(Throwable causa) {
        super("Un número no cabe en su columna", causa);
    }

    /** Si alguna causa es una {@link java.sql.SQLException} de desborde numérico. */
    public static boolean esDesborde(Throwable e) {
        for (Throwable c = e; c != null; c = c.getCause() == c ? null : c.getCause()) {
            if (c instanceof java.sql.SQLException s && SQLSTATE.equals(s.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
