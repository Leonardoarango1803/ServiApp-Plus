package pe.gestion.auth.servicio;

import java.util.Map;

import org.springframework.stereotype.Component;

import pe.gestion.auth.control.MembresiaRepositorio;
import pe.gestion.compartido.api.ContadorRecursos;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.persistencia.TransaccionControl;

/** Cuenta los usuarios activos de la empresa actual. */
@Component
class ContadorUsuarios implements ContadorRecursos {

    private final MembresiaRepositorio membresias;

    ContadorUsuarios(MembresiaRepositorio membresias) {
        this.membresias = membresias;
    }

    @Override
    @TransaccionControl(readOnly = true)
    public Map<String, Long> contar() {
        return Map.of(USUARIOS, membresias.countByEmpresaIdAndActivoTrue(ContextoEmpresa.requerida()));
    }
}
