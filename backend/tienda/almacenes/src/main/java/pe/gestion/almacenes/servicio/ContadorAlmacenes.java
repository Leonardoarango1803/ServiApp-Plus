package pe.gestion.almacenes.servicio;

import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.ContadorRecursos;

/** Cuenta los almacenes activos de la empresa actual. */
@Component
class ContadorAlmacenes implements ContadorRecursos {

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> contar() {
        Number n = (Number) em.createNativeQuery("SELECT count(*) FROM almacen WHERE activo").getSingleResult();
        return Map.of(ContadorRecursos.ALMACENES, n.longValue());
    }
}
