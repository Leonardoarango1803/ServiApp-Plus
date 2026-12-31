package pe.gestion.personal.servicio;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.FuenteTareas;
import pe.gestion.compartido.persistencia.ConteoPorSede;
import pe.gestion.compartido.seguridad.Modulos;

/**
 * Tareas de personal del inicio: marcar la asistencia de quienes ya empezaron su turno de hoy y, desde el jueves,
 * armar los turnos de la semana siguiente de quienes trabajan esta semana. La sede es la del empleado.
 */
// El turno guarda la hora de Lima sin zona: se compara con la hora de Lima en la base, porque un LocalDateTime
// enviado como parámetro se convierte con la zona de la conexión.
@Component
class FuenteTareasPersonal implements FuenteTareas {

    @PersistenceContext
    private EntityManager em;

    @Override public String modulo() { return Modulos.PERSONAL; }

    @Override
    public Map<String, Set<String>> codigos() {
        return Map.of(MARCAR_ASISTENCIA, Set.of("PERSONAL:ASISTENCIA"), ARMAR_TURNOS, Set.of("PERSONAL:HORARIOS"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Tarea> tareas(Consulta c) {
        List<Tarea> r = new ArrayList<>();
        if (c.pide(MARCAR_ASISTENCIA)) {
            r.addAll(FuenteTareas.juntar(MARCAR_ASISTENCIA,
                    ConteoPorSede.contar(em, "SELECT e.sede_id, count(DISTINCT e.id) FROM horario h "
                            + "JOIN empleado e ON e.id = h.empleado_id WHERE e.estado = 'ACTIVO' AND h.fecha = :hoy "
                            + "AND h.inicio <= (now() AT TIME ZONE 'America/Lima') AND NOT EXISTS (SELECT 1 FROM asistencia a "
                            + "WHERE a.empleado_id = e.id AND a.fecha = :hoy) {SEDES} GROUP BY e.sede_id", "e.sede_id",
                            c.sedes(), Map.of("hoy", c.hoy())),
                    ConteoPorSede.contar(em, "SELECT e.sede_id, count(DISTINCT e.id) FROM asistencia a "
                            + "JOIN empleado e ON e.id = a.empleado_id WHERE a.fecha = :hoy {SEDES} GROUP BY e.sede_id",
                            "e.sede_id", c.sedes(), Map.of("hoy", c.hoy()))));
        }
        if (c.pide(ARMAR_TURNOS) && c.hoy().getDayOfWeek().compareTo(DayOfWeek.THURSDAY) >= 0) {
            LocalDate lunes = c.hoy().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            r.addAll(FuenteTareas.juntar(ARMAR_TURNOS,
                    ConteoPorSede.contar(em, "SELECT e.sede_id, count(DISTINCT e.id) FROM horario h "
                            + "JOIN empleado e ON e.id = h.empleado_id WHERE e.estado = 'ACTIVO' "
                            + "AND h.fecha BETWEEN :lunes AND :domingo AND NOT EXISTS (SELECT 1 FROM horario p "
                            + "WHERE p.empleado_id = e.id AND p.fecha BETWEEN :proximo AND :fin) {SEDES} "
                            + "GROUP BY e.sede_id", "e.sede_id", c.sedes(), Map.of("lunes", lunes,
                            "domingo", lunes.plusDays(6), "proximo", lunes.plusDays(7), "fin", lunes.plusDays(13))),
                    Map.of()));
        }
        return r;
    }
}
