package pe.gestion.plataforma.modulos;

import java.util.UUID;
import java.util.function.LongSupplier;

import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.VerificadorLimites;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.BloqueoTransaccional;
import pe.gestion.plataforma.control.Repositorios.PlanRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.SuscripcionRepositorio;
import pe.gestion.plataforma.empresas.EstadoEmpresas;

/** Límites cuantitativos de la empresa actual: los del período vigente de su suscripción. */
@Component
class LimitesPlan implements VerificadorLimites {

    private final EstadoEmpresas estados;
    private final PlanRepositorio planes;
    private final SuscripcionRepositorio suscripciones;

    /** Base de la empresa actual: ahí se toma el bloqueo de sus recursos. */
    @PersistenceContext
    private EntityManager em;

    LimitesPlan(EstadoEmpresas estados, PlanRepositorio planes, SuscripcionRepositorio suscripciones) {
        this.estados = estados;
        this.planes = planes;
        this.suscripciones = suscripciones;
    }

    @Override
    public void verificar(String recurso, LongSupplier contar) {
        UUID empresa = ContextoEmpresa.requerida();
        // Los límites son los de las condiciones del período vigente; sin suscripción, los del plan.
        var suscripcion = suscripciones.findById(empresa);
        Integer maximo = suscripcion.isPresent()
                ? suscripcion.get().getCondiciones().limites().get(recurso)
                : estados.de(empresa).flatMap(v -> planes.findById(v.planId()))
                        .map(p -> p.getLimites().get(recurso)).orElse(null);
        if (maximo == null) {
            return;
        }
        if (!USUARIOS.equals(recurso)) {
            // Los usuarios se cuentan en la base de control, bajo el bloqueo que ya tomó quien llama.
            if (!em.isJoinedToTransaction()) {
                throw new IllegalStateException(
                        "El límite de " + recurso + " se verifica dentro de la transacción que crea el recurso");
            }
            // Dos creaciones a la vez esperan su turno: la segunda cuenta después del commit de la primera.
            BloqueoTransaccional.tomar(em, "LIMITE:" + recurso + ":" + empresa);
        }
        long cantidadActual = contar.getAsLong();
        if (cantidadActual >= maximo) {
            throw ErrorNegocio.regla("LIMITE_PLAN",
                            "Se alcanzó el límite del plan: máximo " + maximo + " (" + recurso.toLowerCase() + ")")
                    .con("recurso", recurso)
                    .con("maximo", maximo);
        }
    }
}
