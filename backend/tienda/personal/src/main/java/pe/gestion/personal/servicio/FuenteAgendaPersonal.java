package pe.gestion.personal.servicio;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import pe.gestion.compartido.api.FuenteAgenda;
import pe.gestion.compartido.api.FuenteTareas;
import pe.gestion.compartido.seguridad.Modulos;

/**
 * Turnos en la agenda. Con {@code PERSONAL:VER}, los de las sedes de la persona, agrupados por sede, día y turno con el
 * número de personas. Sin él, solo los del empleado vinculado a su usuario; sin empleado vinculado, ninguno.
 */
@Component
class FuenteAgendaPersonal implements FuenteAgenda {

    @PersistenceContext
    private EntityManager em;

    @Override public String fuente() { return TURNO; }
    @Override public String modulo() { return Modulos.PERSONAL; }

    /** Sin permiso obligatorio: decide según la consulta. */
    @Override public Set<String> permisos() { return Set.of(); }

    @Override
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<Evento> eventos(FuenteTareas.Consulta c, LocalDate desde, LocalDate hasta) {
        boolean todos = c.tiene("PERSONAL:VER");
        if (!todos && c.usuarioId() == null) return List.of();
        if (c.sedes().isPresent() && c.sedes().get().isEmpty()) return List.of();
        String sql = "SELECT e.sede_id, h.fecha, t.id, t.nombre, to_char(t.hora_inicio, 'HH24:MI'), "
                + "to_char(t.hora_fin, 'HH24:MI'), count(DISTINCT e.id) FROM horario h "
                + "JOIN empleado e ON e.id = h.empleado_id JOIN turno t ON t.id = h.turno_id "
                + "WHERE e.estado = 'ACTIVO' AND h.fecha BETWEEN :desde AND :hasta"
                + (todos ? "" : " AND e.usuario_id = :yo")
                + (c.sedes().isPresent() ? " AND e.sede_id IN (:sedes)" : "")
                + " GROUP BY e.sede_id, h.fecha, t.id, t.nombre, t.hora_inicio, t.hora_fin ORDER BY h.fecha, t.hora_inicio";
        Query q = em.createNativeQuery(sql).setParameter("desde", desde).setParameter("hasta", hasta);
        if (!todos) q.setParameter("yo", c.usuarioId());
        c.sedes().ifPresent(s -> q.setParameter("sedes", s));
        List<Evento> r = new ArrayList<>();
        for (Object[] f : (List<Object[]>) q.getResultList()) {
            LocalDate dia = f[1] instanceof LocalDate d ? d : ((java.sql.Date) f[1]).toLocalDate();
            long personas = ((Number) f[6]).longValue();
            String detalle = f[4] + " a " + f[5] + (todos ? " · " + personas + (personas == 1 ? " persona" : " personas") : "");
            r.add(new Evento(TURNO, dia, (UUID) f[0], (UUID) f[2], "Turno " + f[3], detalle, null));
        }
        return r;
    }
}
