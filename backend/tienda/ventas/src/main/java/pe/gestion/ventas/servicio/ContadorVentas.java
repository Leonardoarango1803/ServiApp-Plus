package pe.gestion.ventas.servicio;

import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.ContadorRecursos;

/** Cuenta las ventas detalladas no anuladas y los reportes diarios de la empresa actual. */
@Component
class ContadorVentas implements ContadorRecursos {

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> contar() {
        Number n = (Number) em.createNativeQuery("SELECT (SELECT count(*) FROM venta WHERE estado <> 'ANULADA') + (SELECT count(*) FROM reporte_diario)").getSingleResult();
        return Map.of(ContadorRecursos.VENTAS, n.longValue());
    }
}
