package pe.gestion.compartido.persistencia;

import jakarta.persistence.EntityManager;

/**
 * Bloqueo de PostgreSQL que dura hasta el fin de la transacción en curso ({@code pg_advisory_xact_lock}). Sirve para
 * serializar operaciones de "contar y crear" sobre un mismo recurso sin bloquear filas.
 */
public final class BloqueoTransaccional {

    private BloqueoTransaccional() {
    }

    /** Espera y toma el bloqueo de {@code clave} en la base del {@code EntityManager}, dentro de su transacción. */
    public static void tomar(EntityManager em, String clave) {
        em.createNativeQuery("select cast(pg_advisory_xact_lock(hashtextextended(:clave, 0)) as text)")
                .setParameter("clave", clave)
                .getSingleResult();
    }
}
