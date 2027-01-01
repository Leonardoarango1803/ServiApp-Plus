package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.CargosPersonal;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;

/** Acceso a los cargos del personal desde ventas, solo si el módulo PERSONAL tiene acceso efectivo. */
@Component
class PersonalVentas {

    private final ObjectProvider<CargosPersonal> cargos;
    private final AccesoModulo acceso;

    PersonalVentas(ObjectProvider<CargosPersonal> cargos, AccesoModulo acceso) {
        this.cargos = cargos;
        this.acceso = acceso;
    }

    CargosPersonal disponible() {
        CargosPersonal c = cargos.getIfAvailable();
        if (c == null || !acceso.activo(Modulos.PERSONAL)) {
            throw ErrorNegocio.regla("PERSONAL_NO_DISPONIBLE",
                    "El módulo de personal no está activo: no se puede vender al personal");
        }
        return c;
    }

    /** Nombres de los empleados que compraron; no exige el módulo: la venta ya está hecha. */
    java.util.Map<UUID, String> nombres(java.util.Collection<UUID> empleadoIds) {
        CargosPersonal c = empleadoIds.isEmpty() ? null : cargos.getIfAvailable();
        return c == null ? java.util.Map.of() : c.nombres(empleadoIds);
    }

    /** Aviso para las respuestas: verdadero si el cargo haría que la deuda supere el próximo pago; si no, nulo. */
    Boolean superaProximoPago(UUID empleadoId, BigDecimal cargo) {
        return disponible().superaProximoPago(empleadoId, cargo) ? Boolean.TRUE : null;
    }
}
