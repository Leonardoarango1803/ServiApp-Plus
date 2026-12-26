package pe.gestion.personal.servicio;

import java.util.UUID;

import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.personal.datos.Empleado;

/**
 * Acceso por sede a los registros del personal. Leer uno de otra sede responde 404, como si no existiera; cambiarlo,
 * 403 {@code SEDE_NO_PERMITIDA}. Se revisa apenas se encuentra el registro, para no revelar su estado.
 */
@Component
public class AccesoPersonal {

    private final SedeConsulta sedes;

    AccesoPersonal(SedeConsulta sedes) {
        this.sedes = sedes;
    }

    /** El registro es de una sede del usuario. */
    public boolean visible(UUID sedeId) {
        return sedes.visible(sedeId);
    }

    public Empleado leer(Empleado e) {
        if (!visible(e.getSedeId())) {
            throw ErrorNegocio.noEncontrado("Empleado no encontrado");
        }
        return e;
    }

    public Empleado escribir(Empleado e) {
        escribir(e.getSedeId());
        return e;
    }

    /**
     * No exige que la sede esté activa: quien tiene acceso a todas puede cesar, liquidar y pagar al personal de una sede
     * cerrada.
     */
    public void escribir(UUID sedeId) {
        sedes.resolver(sedeId);
    }

    /** Los puestos, sus sueldos base y los turnos son de toda la empresa. */
    public void escribirEnTodas() {
        if (!sedes.accesoTotal()) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA",
                    "Solo quien tiene acceso a todas las sedes cambia los puestos y los turnos");
        }
    }
}
