package pe.gestion.auth.servicio;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.RolesApi;
import pe.gestion.auth.control.Membresia;
import pe.gestion.auth.control.MembresiaRepositorio;
import pe.gestion.compartido.api.UsuariosEmpresa;
import pe.gestion.compartido.contexto.ContextoEmpresa;

/**
 * Usuarios con membresía activa en la empresa actual, con los permisos que les daría su token (la unión de los
 * permisos de sus roles en la base de la empresa).
 */
@Service
class DestinatariosEmpresa implements UsuariosEmpresa {

    private final MembresiaRepositorio membresias;
    private final CuentasApi cuentas;
    private final RolesApi roles;

    DestinatariosEmpresa(MembresiaRepositorio membresias, CuentasApi cuentas, RolesApi roles) {
        this.membresias = membresias;
        this.cuentas = cuentas;
        this.roles = roles;
    }

    @Override
    public List<Destinatario> activos() {
        UUID empresa = ContextoEmpresa.requerida();
        List<Destinatario> r = new ArrayList<>();
        for (Membresia m : membresias.findByEmpresaId(empresa)) {
            if (!m.isActivo()) continue;
            cuentas.cuenta(m.getUsuarioId()).filter(CuentasApi.Cuenta::activo).ifPresent(c ->
                    r.add(new Destinatario(c.id(), c.nombre(), c.correo(), roles.permisosDe(c.id()))));
        }
        return r;
    }
}
