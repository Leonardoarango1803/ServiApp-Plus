package pe.gestion.auth;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.auth.datos.Rol;
import pe.gestion.auth.datos.RolRepositorio;
import pe.gestion.auth.datos.UsuarioRol;
import pe.gestion.auth.datos.UsuarioRolRepositorio;
import pe.gestion.compartido.error.ErrorNegocio;

/** API pública de roles y permisos de la empresa actual (base de la empresa). */
@Service
public class RolesApi {

    private static final Pattern PERMISO = Pattern.compile("^[A-Z_]+:[A-Z_]+$");

    /** Prefijo reservado de las autoridades de la plataforma: nunca puede ser un permiso de empresa. */
    public static final String RESERVADO_PLATAFORMA = "PLATAFORMA";

    /** Si el permiso pertenece al espacio reservado de la plataforma. */
    public static boolean reservado(String permiso) {
        return permiso != null && permiso.startsWith(RESERVADO_PLATAFORMA);
    }

    private final RolRepositorio roles;
    private final UsuarioRolRepositorio usuarioRoles;

    public RolesApi(RolRepositorio roles, UsuarioRolRepositorio usuarioRoles) {
        this.roles = roles;
        this.usuarioRoles = usuarioRoles;
    }

    public static void validarPermisos(Collection<String> permisos) {
        for (String p : permisos) {
            if (p == null || !PERMISO.matcher(p).matches()) {
                throw ErrorNegocio.validacion("permisos", "Permiso con formato inválido (MODULO:ACCION): " + p);
            }
            if (reservado(p)) {
                throw ErrorNegocio.validacion("permisos", "Los permisos de la plataforma no se asignan a roles: " + p);
            }
        }
    }

    /** Crea el rol Administrador si no existe, le asigna los permisos y lo vincula al usuario. Idempotente. */
    @Transactional
    public void asegurarRolAdministrador(Set<String> permisos, UUID usuarioAdmin) {
        Rol rol = roles.findByNombre(Rol.ADMINISTRADOR)
                .orElseGet(() -> roles.save(new Rol(Rol.ADMINISTRADOR, "Todos los permisos de los módulos contratados", true)));
        rol.reemplazarPermisos(permisos);
        UsuarioRol.Clave clave = new UsuarioRol.Clave(usuarioAdmin, rol.getId());
        if (!usuarioRoles.existsById(clave)) {
            usuarioRoles.save(new UsuarioRol(usuarioAdmin, rol.getId()));
        }
    }

    @Transactional
    public void sincronizarPermisosAdministrador(Set<String> permisos) {
        roles.findByNombre(Rol.ADMINISTRADOR).ifPresent(r -> r.reemplazarPermisos(permisos));
    }

    @Transactional(readOnly = true)
    public Set<String> permisosDe(UUID usuarioId) {
        Set<String> permisos = new HashSet<>();
        roles.rolesDeUsuario(usuarioId).forEach(r -> permisos.addAll(r.getPermisos()));
        return permisos;
    }

    /** Nombres de los roles del usuario en la empresa actual, ordenados. */
    @Transactional(readOnly = true)
    public java.util.List<String> nombresDeRoles(UUID usuarioId) {
        return roles.rolesDeUsuario(usuarioId).stream().map(Rol::getNombre).sorted().toList();
    }

    /** Rechaza la lista si algún rol no existe en la empresa. */
    @Transactional(readOnly = true)
    public void exigirExistentes(Collection<UUID> rolIds) {
        for (UUID rolId : rolIds) {
            if (!roles.existsById(rolId)) {
                throw ErrorNegocio.validacion("roles", "Rol inexistente: " + rolId);
            }
        }
    }

    @Transactional
    public void asignarRoles(UUID usuarioId, Collection<UUID> rolIds) {
        exigirExistentes(rolIds);
        usuarioRoles.eliminarDeUsuario(usuarioId);
        usuarioRoles.flush();
        rolIds.forEach(r -> usuarioRoles.save(new UsuarioRol(usuarioId, r)));
        // Si alguien borró un rol en medio, falla aquí y quien llama puede deshacer lo suyo.
        usuarioRoles.flush();
    }
}
