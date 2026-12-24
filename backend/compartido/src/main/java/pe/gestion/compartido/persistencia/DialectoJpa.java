package pe.gestion.compartido.persistencia;

import org.springframework.dao.DataAccessException;
import org.springframework.orm.jpa.vendor.HibernateJpaDialect;

/**
 * Dialecto de Hibernate que traduce un desborde numérico a {@link NumeroNoCabeEnColumna} en vez de
 * {@link org.springframework.dao.DataIntegrityViolationException}. Vale para los repositorios y para el commit de la
 * transacción, que traducen con el dialecto de la fábrica de {@code EntityManager}.
 */
class DialectoJpa extends HibernateJpaDialect {

    @Override
    public DataAccessException translateExceptionIfPossible(RuntimeException ex) {
        DataAccessException t = super.translateExceptionIfPossible(ex);
        if (t != null && !(t instanceof NumeroNoCabeEnColumna) && NumeroNoCabeEnColumna.esDesborde(ex)) {
            return new NumeroNoCabeEnColumna(ex);
        }
        return t;
    }
}
