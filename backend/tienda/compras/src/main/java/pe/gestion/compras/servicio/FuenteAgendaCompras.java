package pe.gestion.compras.servicio;

import java.math.BigDecimal;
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

/** Recepciones en camino o en el terminal, el día en que se espera su llegada a la tienda. */
@Component
class FuenteAgendaCompras implements FuenteAgenda {

    @PersistenceContext
    private EntityManager em;

    @Override public String fuente() { return RECEPCION; }
    @Override public String modulo() { return Modulos.COMPRAS; }

    @Override
    public Set<String> permisos() {
        return Set.of("COMPRAS:VER", "COMPRAS:RECIBIR", "COMPRAS:GESTIONAR", "COMPRAS:APROBAR");
    }

    @Override
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<Evento> eventos(FuenteTareas.Consulta c, LocalDate desde, LocalDate hasta) {
        if (c.sedes().isPresent() && c.sedes().get().isEmpty()) return List.of();
        Query q = em.createNativeQuery("SELECT r.id, r.sede_id, r.numero, r.llegada_esperada, "
                + "coalesce(p.nombre, r.agencia), r.bultos_enviados FROM recepcion r "
                + "LEFT JOIN proveedor p ON p.id = r.proveedor_id "
                + "WHERE r.estado IN ('EN_CAMINO', 'EN_TERMINAL') AND r.llegada_esperada BETWEEN :desde AND :hasta"
                + (c.sedes().isPresent() ? " AND r.sede_id IN (:sedes)" : "") + " ORDER BY r.llegada_esperada, r.numero")
                .setParameter("desde", desde).setParameter("hasta", hasta);
        c.sedes().ifPresent(s -> q.setParameter("sedes", s));
        List<Evento> r = new ArrayList<>();
        for (Object[] f : (List<Object[]>) q.getResultList()) {
            LocalDate dia = f[3] instanceof LocalDate d ? d : ((java.sql.Date) f[3]).toLocalDate();
            String bultos = f[5] == null ? "" : " (" + f[5] + " bultos)";
            r.add(new Evento(RECEPCION, dia, (UUID) f[1], (UUID) f[0], "Recepción " + f[2] + " por llegar" + bultos,
                    (String) f[4], (BigDecimal) null));
        }
        return r;
    }
}
