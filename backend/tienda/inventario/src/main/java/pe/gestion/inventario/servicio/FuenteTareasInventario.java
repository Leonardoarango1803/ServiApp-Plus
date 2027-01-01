package pe.gestion.inventario.servicio;

import java.util.ArrayList;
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
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.persistencia.ConteoPorSede;
import pe.gestion.compartido.seguridad.Modulos;

/**
 * Tareas de inventario del inicio: reponer los productos bajo su mínimo, recibir los traslados que llegan a la sede y
 * atender las solicitudes de traslado que piden a la sede.
 */
@Component
class FuenteTareasInventario implements FuenteTareas {

    @PersistenceContext
    private EntityManager em;

    private final ConsultasInventario consultas;
    private final SedeConsulta sedes;

    FuenteTareasInventario(ConsultasInventario consultas, SedeConsulta sedes) {
        this.consultas = consultas;
        this.sedes = sedes;
    }

    @Override public String modulo() { return Modulos.INVENTARIO; }

    @Override
    public Map<String, Set<String>> codigos() {
        return Map.of(REPONER_PRODUCTOS, Set.of("INVENTARIO:INGRESAR", "COMPRAS:ANOTAR"),
                RECIBIR_TRASLADOS, Set.of("INVENTARIO:RECIBIR"),
                ATENDER_SOLICITUDES, Set.of("INVENTARIO:TRASLADAR"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Tarea> tareas(Consulta c) {
        List<Tarea> r = new ArrayList<>();
        Map<String, Object> hoy = Map.of("desde", ConteoPorSede.inicio(c.hoy()), "hasta", ConteoPorSede.fin(c.hoy()));
        if (c.pide(REPONER_PRODUCTOS)) {
            // El mínimo es del producto y se compara con el stock de los almacenes activos de cada sede.
            Map<UUID, Long> bajo = new HashMap<>();
            for (SedeConsulta.SedeInfo s : sedes.todas()) {
                if (!s.activa() || !c.incluye(s.id())) continue;
                int n = consultas.bajoMinimoEnSede(s.id()).size();
                if (n > 0) bajo.put(s.id(), (long) n);
            }
            r.addAll(FuenteTareas.juntar(REPONER_PRODUCTOS, bajo, Map.of()));
        }
        if (c.pide(RECIBIR_TRASLADOS)) {
            Map<UUID, Long> enTransito = ConteoPorSede.contar(em, "SELECT t.sede_destino_id, count(*) FROM traslado t "
                    + "WHERE t.estado = 'EN_TRANSITO' {SEDES} GROUP BY t.sede_destino_id", "t.sede_destino_id",
                    c.sedes(), Map.of());
            Map<UUID, Long> recibidos = ConteoPorSede.contar(em, "SELECT t.sede_destino_id, count(*) FROM traslado t "
                    + "WHERE t.estado IN ('RECIBIDO', 'RECIBIDO_CON_DIFERENCIAS') AND t.recibido_en >= :desde "
                    + "AND t.recibido_en < :hasta {SEDES} GROUP BY t.sede_destino_id", "t.sede_destino_id",
                    c.sedes(), hoy);
            r.addAll(FuenteTareas.juntar(RECIBIR_TRASLADOS, enTransito, recibidos));
        }
        if (c.pide(ATENDER_SOLICITUDES)) {
            Map<UUID, Long> pendientes = ConteoPorSede.contar(em, "SELECT s.sede_origen_id, count(*) "
                    + "FROM solicitud_traslado s WHERE s.estado = 'PENDIENTE' {SEDES} GROUP BY s.sede_origen_id",
                    "s.sede_origen_id", c.sedes(), Map.of());
            Map<UUID, Long> atendidas = ConteoPorSede.contar(em, "SELECT s.sede_origen_id, count(*) "
                    + "FROM solicitud_traslado s WHERE s.estado IN ('ATENDIDA', 'RECHAZADA') AND s.resuelto_en >= :desde "
                    + "AND s.resuelto_en < :hasta {SEDES} GROUP BY s.sede_origen_id", "s.sede_origen_id", c.sedes(), hoy);
            r.addAll(FuenteTareas.juntar(ATENDER_SOLICITUDES, pendientes, atendidas));
        }
        return r;
    }
}
