package pe.gestion.plataforma.sedes;

import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.ContadorRecursos;

/** Cuenta las sedes activas de la empresa actual. */
@Component
class ContadorSedes implements ContadorRecursos {

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> contar() {
        Number n = (Number) em.createNativeQuery("SELECT count(*) FROM sede WHERE activo").getSingleResult();
        return Map.of(ContadorRecursos.SEDES, n.longValue());
    }
}
