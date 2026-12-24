package pe.gestion.caja.servicio;

import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.ContadorRecursos;

/** Cuenta las cajas activas de la empresa actual. */
@Component
class ContadorCajas implements ContadorRecursos {

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> contar() {
        Number n = (Number) em.createNativeQuery("SELECT count(*) FROM caja WHERE activo").getSingleResult();
        return Map.of(ContadorRecursos.CAJAS, n.longValue());
    }
}
