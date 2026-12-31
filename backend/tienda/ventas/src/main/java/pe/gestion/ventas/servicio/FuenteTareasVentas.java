package pe.gestion.ventas.servicio;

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

/** Tarea de ventas del inicio: cobrar los créditos de clientes que vencen hoy o ya vencieron. */
@Component
class FuenteTareasVentas implements FuenteTareas {

    @PersistenceContext
    private EntityManager em;

    @Override public String modulo() { return Modulos.VENTAS; }

    @Override
    public Map<String, Set<String>> codigos() {
        return Map.of(COBRAR_CLIENTES, Set.of("VENTAS:COBRAR"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Tarea> tareas(Consulta c) {
        return FuenteTareas.juntar(COBRAR_CLIENTES, ConteoPorSede.contar(em, "SELECT k.sede_id, count(*) "
                + "FROM cuenta_cobrar k WHERE k.estado = 'PENDIENTE' AND k.saldo > 0 AND k.vencimiento <= :dia "
                + "{SEDES} GROUP BY k.sede_id", "k.sede_id", c.sedes(), Map.of("dia", c.hoy())), Map.of());
    }
}
