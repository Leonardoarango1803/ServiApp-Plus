package pe.gestion.auth.servicio;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.RolesApi;
import pe.gestion.auth.datos.Rol;
import pe.gestion.auth.datos.RolRepositorio;
import pe.gestion.auth.datos.UsuarioRolRepositorio;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.api.CatalogoPermisos;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.error.ErrorNegocio;

/** Roles definidos por la empresa. */
@Service
@Transactional
public class RolesServicio {

    public record RolVista(UUID id, String nombre, String descripcion, boolean sistema, Set<String> permisos) {
        static RolVista de(Rol r) {
            return new RolVista(r.getId(), r.getNombre(), r.getDescripcion(), r.isSistema(), Set.copyOf(r.getPermisos()));
        }
    }

    private final RolRepositorio roles;
    private final UsuarioRolRepositorio usuariosRoles;
    private final ObjectProvider<CatalogoPermisos> catalogo;
    private final CuentasApi cuentas;
    private final TransactionTemplate txEmpresa;
    private final ObjectProvider<RegistroAuditoria> auditoria;

    RolesServicio(RolRepositorio roles, UsuarioRolRepositorio usuariosRoles, ObjectProvider<CatalogoPermisos> catalogo,
                  CuentasApi cuentas, PlatformTransactionManager transactionManager,
                  ObjectProvider<RegistroAuditoria> auditoria) {
        this.roles = roles;
        this.usuariosRoles = usuariosRoles;
        this.catalogo = catalogo;
        this.cuentas = cuentas;
        this.txEmpresa = new TransactionTemplate(transactionManager);
        this.auditoria = auditoria;
    }

    private void auditar(String codigo, UUID rolId, Cambios cambios) {
        auditoria.ifAvailable(a -> a.accion(Accion.de(Modulos.CONFIGURACION, codigo, "ROL", rolId).cambios(cambios)));
    }

    /** Formato, espacio reservado de la plataforma y existencia en el catálogo de módulos. */
    private void validar(Set<String> permisos) {
        RolesApi.validarPermisos(permisos);
        CatalogoPermisos c = catalogo.getIfAvailable();
        if (c == null) {
            return;
        }
        Set<String> conocidos = c.todos();
        for (String p : permisos) {
            if (!conocidos.contains(p)) {
                throw ErrorNegocio.validacion("permisos", "Permiso inexistente en el catálogo de módulos: " + p);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<RolVista> listar() {
        return roles.findAll().stream().map(RolVista::de).toList();
    }

    public RolVista crear(String nombre, String descripcion, Set<String> permisos) {
        validar(permisos);
        if (roles.findByNombre(nombre).isPresent()) {
            throw ErrorNegocio.conflicto("Ya existe un rol con ese nombre");
        }
        Rol rol = new Rol(nombre, descripcion, false);
        rol.reemplazarPermisos(permisos);
        RolVista v = RolVista.de(roles.save(rol));
        auditar("ROLES.ROL_CREADO", v.id(), Cambios.nuevos().de("nombre", null, v.nombre())
                .de("descripcion", null, v.descripcion()).de("permisos", Set.of(), v.permisos()));
        return v;
    }

    private record Actualizado(RolVista vista, List<UUID> afectados, Cambios cambios) {}

    /**
     * Edita el rol en su propia transacción y, ya confirmada, sube la versión de la membresía de quienes lo tienen si
     * cambiaron sus permisos: sus tokens de acceso dejan de servir y la renovación trae los permisos nuevos. Subirla
     * después del commit evita que un token emitido entre ambos pasos lleve los permisos viejos con la versión nueva.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public RolVista actualizar(UUID id, String nombre, String descripcion, Set<String> permisos) {
        Actualizado r = txEmpresa.execute(estado -> {
            Rol rol = roles.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Rol no encontrado"));
            if (rol.isSistema()) {
                throw ErrorNegocio.conflicto("El rol de sistema no se puede modificar");
            }
            validar(permisos);
            roles.findByNombre(nombre).filter(o -> !o.getId().equals(id)).ifPresent(o -> {
                throw ErrorNegocio.conflicto("Ya existe un rol con ese nombre");
            });
            boolean cambian = !Set.copyOf(rol.getPermisos()).equals(Set.copyOf(permisos));
            Cambios cambios = Cambios.nuevos().de("nombre", rol.getNombre(), nombre)
                    .de("descripcion", rol.getDescripcion(), descripcion)
                    .de("permisos", Set.copyOf(rol.getPermisos()), Set.copyOf(permisos));
            rol.setNombre(nombre);
            rol.setDescripcion(descripcion);
            rol.reemplazarPermisos(permisos);
            return new Actualizado(RolVista.de(rol), cambian ? usuariosRoles.usuariosConRol(id) : List.of(), cambios);
        });
        cuentas.subirVersiones(r.afectados(), ContextoEmpresa.requerida());
        auditoria.ifAvailable(a -> a.accion(Accion.de(Modulos.CONFIGURACION, "ROLES.ROL_EDITADO", "ROL", id)
                .cambios(r.cambios()).detalle("usuariosAfectados", r.afectados().size())));
        return r.vista();
    }

    /**
     * Borra un rol que nadie tiene; cuentan también las personas pendientes y las desactivadas. Si alguien lo recibe
     * mientras se borra, lo rechaza la clave foránea y se responde igual.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void eliminar(UUID id) {
        RolVista borrado;
        try {
            borrado = txEmpresa.execute(estado -> {
                Rol rol = roles.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Rol no encontrado"));
                if (rol.isSistema()) {
                    throw ErrorNegocio.conflicto("El rol de sistema no se puede borrar");
                }
                int personas = usuariosRoles.usuariosConRol(id).size();
                if (personas > 0) {
                    throw enUso(personas);
                }
                RolVista v = RolVista.de(rol);
                roles.delete(rol);
                roles.flush();
                return v;
            });
        } catch (DataIntegrityViolationException e) {
            throw enUso(usuariosRoles.usuariosConRol(id).size());
        }
        auditar("ROLES.ROL_ELIMINADO", id, Cambios.nuevos().de("nombre", borrado.nombre(), null)
                .de("descripcion", borrado.descripcion(), null).de("permisos", borrado.permisos(), Set.of()));
    }

    private static ErrorNegocio enUso(int personas) {
        return new ErrorNegocio(HttpStatus.CONFLICT, "ROL_EN_USO", (personas == 1 ? "Una persona tiene este rol"
                : personas + " personas tienen este rol") + ": asigne otro antes de borrarlo")
                .con("personas", personas);
    }
}
