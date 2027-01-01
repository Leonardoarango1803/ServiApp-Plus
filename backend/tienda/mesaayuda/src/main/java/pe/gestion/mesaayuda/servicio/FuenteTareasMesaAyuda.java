package pe.gestion.mesaayuda.servicio;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.FuenteTareas;
import pe.gestion.compartido.seguridad.Modulos;

/**
 * Tarea de mesa de ayuda del inicio: responder las conversaciones abiertas, asignadas a la persona o sin asignar, cuyo
 * último mensaje (sin contar las notas internas) es del cliente. La mesa de ayuda es de toda la empresa: sin sede.
 */
@Component
class FuenteTareasMesaAyuda implements FuenteTareas {

    @PersistenceContext
    private EntityManager em;

    @Override public String modulo() { return Modulos.MESA_AYUDA; }

    @Override
    public Map<String, Set<String>> codigos() {
        return Map.of(RESPONDER_MENSAJES, Set.of("MESA_AYUDA:ATENDER"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Tarea> tareas(Consulta c) {
        if (c.usuarioId() == null) return List.of();
        Number n = (Number) em.createNativeQuery("SELECT count(*) FROM conversacion c WHERE c.estado = 'ABIERTA' "
                        + "AND (c.asignado_a = :yo OR c.asignado_a IS NULL) AND (SELECT m.direccion "
                        + "FROM mensaje_atencion m WHERE m.conversacion_id = c.id AND m.direccion <> 'NOTA' "
                        + "ORDER BY m.secuencia DESC LIMIT 1) = 'ENTRANTE'")
                .setParameter("yo", c.usuarioId()).getSingleResult();
        Map<UUID, Long> sinSede = new HashMap<>();
        if (n.longValue() > 0) sinSede.put(null, n.longValue());
        return FuenteTareas.juntar(RESPONDER_MENSAJES, sinSede, Map.of());
    }
}
