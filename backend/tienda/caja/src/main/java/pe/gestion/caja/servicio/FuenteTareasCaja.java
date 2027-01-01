package pe.gestion.caja.servicio;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.FuenteTareas;
import pe.gestion.compartido.persistencia.ConteoPorSede;
import pe.gestion.compartido.seguridad.Modulos;

/**
 * Tareas de caja del inicio, sin montos: abrir la caja en cada sede con cajas activas y cerrar las abiertas. Sin
 * {@code CAJA:SUPERVISAR}, solo el cierre de la caja que abrió la persona.
 */
@Component
class FuenteTareasCaja implements FuenteTareas {

    private static final Set<String> OPERAR = Set.of("CAJA:OPERAR");

    @PersistenceContext
    private EntityManager em;

    @Override public String modulo() { return Modulos.CAJA; }

    @Override
    public Map<String, Set<String>> codigos() {
        return Map.of(ABRIR_CAJA, OPERAR, CERRAR_CAJA, OPERAR);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Tarea> tareas(Consulta c) {
        List<Tarea> r = new ArrayList<>();
        if (c.pide(ABRIR_CAJA)) {
            // Una por sede con cajas activas: hecha si hoy se abrió alguna.
            Map<UUID, Long> conCajas = ConteoPorSede.contar(em, "SELECT c.sede_id, 1 FROM caja c WHERE c.activo "
                    + "{SEDES} GROUP BY c.sede_id", "c.sede_id", c.sedes(), Map.of());
            Map<UUID, Long> abiertas = ConteoPorSede.contar(em, "SELECT s.sede_id, 1 FROM caja_sesion s "
                    + "WHERE s.fecha = :hoy {SEDES} GROUP BY s.sede_id", "s.sede_id", c.sedes(), Map.of("hoy", c.hoy()));
            Map<UUID, Long> pendientes = new java.util.HashMap<>();
            conCajas.keySet().stream().filter(s -> !abiertas.containsKey(s)).forEach(s -> pendientes.put(s, 1L));
            r.addAll(FuenteTareas.juntar(ABRIR_CAJA, pendientes, abiertas));
        }
        if (c.pide(CERRAR_CAJA)) {
            boolean todas = c.tiene("CAJA:SUPERVISAR");
            String propia = todas ? "" : " AND s.usuario_id = :yo ";
            Map<String, Object> p = todas ? Map.of() : Map.of("yo", c.usuarioId());
            Map<UUID, Long> pendientes = ConteoPorSede.contar(em, "SELECT s.sede_id, count(*) FROM caja_sesion s "
                    + "WHERE s.estado = 'ABIERTA'" + propia + "{SEDES} GROUP BY s.sede_id", "s.sede_id", c.sedes(), p);
            Map<String, Object> ph = new java.util.HashMap<>(p);
            ph.put("desde", ConteoPorSede.inicio(c.hoy()));
            ph.put("hasta", ConteoPorSede.fin(c.hoy()));
            Map<UUID, Long> hechas = ConteoPorSede.contar(em, "SELECT s.sede_id, count(*) FROM caja_sesion s "
                    + "WHERE s.estado = 'CERRADA' AND s.cerrada_en >= :desde AND s.cerrada_en < :hasta" + propia
                    + "{SEDES} GROUP BY s.sede_id", "s.sede_id", c.sedes(), ph);
            r.addAll(FuenteTareas.juntar(CERRAR_CAJA, pendientes, hechas));
        }
        return r;
    }
}
