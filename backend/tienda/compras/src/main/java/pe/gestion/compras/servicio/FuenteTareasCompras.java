package pe.gestion.compras.servicio;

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
 * Tareas de compras del inicio: enviar la lista de compra, recibir, contar y aprobar las recepciones y pagar a los
 * proveedores lo que vence hoy o ya venció. Una recepción en camino es tarea de hoy solo si se espera hoy o antes.
 */
@Component
class FuenteTareasCompras implements FuenteTareas {

    @PersistenceContext
    private EntityManager em;

    @Override public String modulo() { return Modulos.COMPRAS; }

    @Override
    public Map<String, Set<String>> codigos() {
        return Map.of(ENVIAR_LISTA_COMPRA, Set.of("COMPRAS:ANOTAR"),
                RECIBIR_COMPRAS, Set.of("COMPRAS:RECIBIR"),
                CONTAR_RECIBIDO, Set.of("COMPRAS:RECIBIR"),
                APROBAR_RECIBIDO, Set.of("COMPRAS:APROBAR"),
                PAGAR_PROVEEDORES, Set.of("COMPRAS:PAGAR"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Tarea> tareas(Consulta c) {
        List<Tarea> r = new ArrayList<>();
        Map<String, Object> hoy = Map.of("desde", ConteoPorSede.inicio(c.hoy()), "hasta", ConteoPorSede.fin(c.hoy()));
        if (c.pide(ENVIAR_LISTA_COMPRA)) {
            r.addAll(FuenteTareas.juntar(ENVIAR_LISTA_COMPRA,
                    contar("SELECT p.sede_id, count(*) FROM pedido_compra p WHERE p.estado = 'ABIERTA' AND EXISTS "
                            + "(SELECT 1 FROM pedido_linea l WHERE l.pedido_id = p.id) {SEDES} GROUP BY p.sede_id",
                            "p.sede_id", c, Map.of()),
                    contar("SELECT p.sede_id, count(*) FROM pedido_compra p WHERE p.enviado_en >= :desde "
                            + "AND p.enviado_en < :hasta {SEDES} GROUP BY p.sede_id", "p.sede_id", c, hoy)));
        }
        if (c.pide(RECIBIR_COMPRAS)) {
            r.addAll(FuenteTareas.juntar(RECIBIR_COMPRAS,
                    contar("SELECT r.sede_id, count(*) FROM recepcion r WHERE (r.estado = 'EN_TERMINAL' OR "
                            + "(r.estado = 'EN_CAMINO' AND r.llegada_esperada <= :dia)) {SEDES} GROUP BY r.sede_id",
                            "r.sede_id", c, Map.of("dia", c.hoy())),
                    contar("SELECT r.sede_id, count(*) FROM recepcion r WHERE r.estado <> 'ANULADA' "
                            + "AND r.llegada_tienda_en >= :desde AND r.llegada_tienda_en < :hasta {SEDES} "
                            + "GROUP BY r.sede_id", "r.sede_id", c, hoy)));
        }
        if (c.pide(CONTAR_RECIBIDO)) {
            r.addAll(FuenteTareas.juntar(CONTAR_RECIBIDO,
                    contar("SELECT r.sede_id, count(*) FROM recepcion r WHERE r.estado = 'RECIBIDA' {SEDES} "
                            + "GROUP BY r.sede_id", "r.sede_id", c, Map.of()),
                    contar("SELECT r.sede_id, count(*) FROM recepcion r WHERE r.estado <> 'ANULADA' "
                            + "AND r.conteo_terminado_en >= :desde AND r.conteo_terminado_en < :hasta {SEDES} "
                            + "GROUP BY r.sede_id", "r.sede_id", c, hoy)));
        }
        if (c.pide(APROBAR_RECIBIDO)) {
            r.addAll(FuenteTareas.juntar(APROBAR_RECIBIDO,
                    contar("SELECT r.sede_id, count(*) FROM recepcion r WHERE r.estado = 'POR_APROBAR' {SEDES} "
                            + "GROUP BY r.sede_id", "r.sede_id", c, Map.of()),
                    contar("SELECT r.sede_id, count(*) FROM recepcion r WHERE r.estado = 'APROBADA' "
                            + "AND r.aprobado_en >= :desde AND r.aprobado_en < :hasta {SEDES} GROUP BY r.sede_id",
                            "r.sede_id", c, hoy)));
        }
        if (c.pide(PAGAR_PROVEEDORES)) {
            r.addAll(FuenteTareas.juntar(PAGAR_PROVEEDORES,
                    contar("SELECT d.sede_id, count(*) FROM documento_pagar d WHERE d.estado = 'PENDIENTE' "
                            + "AND d.saldo > 0 AND d.vencimiento <= :dia {SEDES} GROUP BY d.sede_id", "d.sede_id", c,
                            Map.of("dia", c.hoy())),
                    Map.of()));
        }
        return r;
    }

    private Map<UUID, Long> contar(String sql, String columna, Consulta c, Map<String, Object> p) {
        return ConteoPorSede.contar(em, sql, columna, c.sedes(), p);
    }
}
