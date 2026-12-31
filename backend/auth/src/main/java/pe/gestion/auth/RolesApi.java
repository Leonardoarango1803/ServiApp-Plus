package pe.gestion.auth;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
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
            int siguiente = usuarioRoles.findByUsuarioId(usuarioAdmin).stream().mapToInt(UsuarioRol::getOrden).max()
                    .orElse(0) + 1;
            usuarioRoles.save(new UsuarioRol(usuarioAdmin, rol.getId(), siguiente));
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
    public List<String> nombresDeRoles(UUID usuarioId) {
        return roles.rolesDeUsuario(usuarioId).stream().map(Rol::getNombre).sorted().toList();
    }

    /** Un rol de la empresa, con sus permisos. */
    public record RolResumen(UUID id, String nombre, boolean sistema, Set<String> permisos) {}

    @Transactional(readOnly = true)
    public Optional<RolResumen> rol(UUID rolId) {
        return roles.findById(rolId).map(r -> new RolResumen(r.getId(), r.getNombre(), r.isSistema(),
                Set.copyOf(r.getPermisos())));
    }

    /** Los roles de la persona en el orden en que se le dieron; el primero es el principal. */
    @Transactional(readOnly = true)
    public List<RolResumen> rolesOrdenados(UUID usuarioId) {
        return roles.rolesDeUsuario(usuarioId).stream()
                .map(r -> new RolResumen(r.getId(), r.getNombre(), r.isSistema(), Set.copyOf(r.getPermisos())))
                .toList();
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

    /**
     * Reemplaza los roles de la persona. Los que conserva mantienen su orden y los nuevos van al final, en el orden
     * recibido: enviar los mismos roles en otro orden no cambia el principal. Al quitar el principal, lo es el siguiente.
     */
    @Transactional
    public void asignarRoles(UUID usuarioId, Collection<UUID> rolIds) {
        exigirExistentes(rolIds);
        Set<UUID> pedidos = new LinkedHashSet<>(rolIds);
        List<UUID> orden = new ArrayList<>();
        usuarioRoles.rolesEnOrden(usuarioId).stream().filter(pedidos::contains).forEach(orden::add);
        pedidos.stream().filter(r -> !orden.contains(r)).forEach(orden::add);
        usuarioRoles.eliminarDeUsuario(usuarioId);
        usuarioRoles.flush();
        for (int i = 0; i < orden.size(); i++) {
            usuarioRoles.save(new UsuarioRol(usuarioId, orden.get(i), i + 1));
        }
        // Si alguien borró un rol en medio, falla aquí y quien llama puede deshacer lo suyo.
        usuarioRoles.flush();
    }
}
