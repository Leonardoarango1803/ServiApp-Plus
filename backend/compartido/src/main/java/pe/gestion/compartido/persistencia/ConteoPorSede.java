package pe.gestion.compartido.persistencia;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import pe.gestion.compartido.tiempo.Fechas;

/**
 * Conteos por sede en SQL nativo para las tareas del inicio: cuentan en la base, sin traer filas. La consulta devuelve
 * {@code (sede_id, cantidad)} y lleva {@code {SEDES}} donde va el filtro de sedes; sin sedes (todas) se quita.
 */
public final class ConteoPorSede {

    private ConteoPorSede() {}

    /**
     * Ejecuta la consulta y devuelve la cantidad por sede (la clave nula es lo que no tiene sede).
     *
     * @param columna columna de la sede para el filtro, con su alias
     */
    @SuppressWarnings("unchecked")
    public static Map<UUID, Long> contar(EntityManager em, String sql, String columna, Optional<Set<UUID>> sedes,
                                         Map<String, Object> parametros) {
        if (sedes.isPresent() && sedes.get().isEmpty()) {
            return Map.of();
        }
        String texto = sql.replace("{SEDES}", sedes.isPresent() ? " AND " + columna + " IN (:sedes) " : " ");
        Query q = em.createNativeQuery(texto);
        sedes.ifPresent(s -> q.setParameter("sedes", s));
        parametros.forEach(q::setParameter);
        Map<UUID, Long> r = new HashMap<>();
        for (Object[] fila : (List<Object[]>) q.getResultList()) {
            r.merge((UUID) fila[0], ((Number) fila[1]).longValue(), Long::sum);
        }
        return r;
    }

    /** Inicio del día en Lima, para comparar con columnas {@code TIMESTAMPTZ}. */
    public static OffsetDateTime inicio(LocalDate dia) {
        return dia.atStartOfDay(Fechas.ZONA).toOffsetDateTime();
    }

    /** Inicio del día siguiente en Lima. */
    public static OffsetDateTime fin(LocalDate dia) {
        return inicio(dia.plusDays(1));
    }
}
