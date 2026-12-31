package pe.gestion.auth;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.auth.datos.Rol;
import pe.gestion.auth.datos.RolRepositorio;
import pe.gestion.auth.datos.UsuarioRolRepositorio;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;

/**
 * Protección de las personas administradoras de la empresa actual: las que tienen el rol de sistema Administrador y una
 * membresía activa. Los roles están en la base de la empresa y las membresías en la de control, así que ninguna
 * transacción cubre las dos: cada método bloquea la fila del rol Administrador hasta el fin de la transacción de la
 * empresa de quien llama, y dos operaciones que quitan administradoras pasan de una en una. Quien llama hace el cambio
 * dentro de esa misma transacción.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AdministradoresApi {

    private static final String EDITAR_ROLES = "CONFIGURACION:ROLES";
    private static final String GESTIONAR_USUARIOS = "CONFIGURACION:USUARIOS";

    private final RolRepositorio roles;
    private final UsuarioRolRepositorio usuariosRoles;
    private final CuentasApi cuentas;

    AdministradoresApi(RolRepositorio roles, UsuarioRolRepositorio usuariosRoles, CuentasApi cuentas) {
        this.roles = roles;
        this.usuariosRoles = usuariosRoles;
        this.cuentas = cuentas;
    }

    /**
     * Comprueba que quien hace la solicitud puede cambiar los roles de la persona a {@code rolesNuevos} y que la
     * empresa conserva una administradora activa. Con roles vacíos, la persona se queda sin ninguno.
     */
    public void comprobarCambioDeRoles(UUID usuarioId, Set<UUID> rolesNuevos) {
        UUID rol = bloquearRol();
        boolean tenia = usuariosRoles.usuariosConRol(rol).contains(usuarioId);
        boolean tendra = rolesNuevos.contains(rol);
        Set<UUID> agregados = new HashSet<>(rolesNuevos);
        roles.rolesDeUsuario(usuarioId).forEach(r -> agregados.remove(r.getId()));
        if (tenia != tendra || editanRoles(agregados)) {
            exigirAdministradora(rol);
        }
        if (tenia && !tendra) {
            exigirOtra(rol, usuarioId);
        }
    }

    /**
     * Comprueba que quien hace la solicitud puede invitar con esos roles. También lo exige si la persona ya tiene el
     * rol Administrador, aunque se le deje: volver a invitar anula su enlace. La
     * cuenta se busca con el bloqueo ya tomado: otra invitación simultánea pudo crearla. Devuelve la cuenta, si existe.
     */
    public Optional<UUID> comprobarInvitacion(String correo, Set<UUID> rolesNuevos) {
        UUID rol = bloquearRol();
        Optional<UUID> cuenta = cuentas.usuarioConCorreo(correo);
        if (rolesNuevos.contains(rol) || editanRoles(rolesNuevos)
                || cuenta.filter(usuariosRoles.usuariosConRol(rol)::contains).isPresent()) {
            exigirAdministradora(rol);
        }
        return cuenta;
    }

    /** Comprueba que quien hace la solicitud puede desactivar a la persona y que queda otra administradora activa. */
    public void comprobarDesactivacion(UUID usuarioId) {
        UUID rol = bloquearRol();
        if (usuariosRoles.usuariosConRol(rol).contains(usuarioId)) {
            exigirAdministradora(rol);
            exigirOtra(rol, usuarioId);
        }
    }

    /**
     * Comprueba que quien hace la solicitud puede devolver el acceso a la persona, o enviarle otra vez su invitación,
     * con los roles que conserva.
     */
    public void comprobarAcceso(UUID usuarioId) {
        UUID rol = bloquearRol();
        Set<UUID> conserva = new HashSet<>();
        roles.rolesDeUsuario(usuarioId).forEach(r -> conserva.add(r.getId()));
        if (conserva.contains(rol) || editanRoles(conserva)) {
            exigirAdministradora(rol);
        }
    }

    /**
     * Toma el turno y responde si quien hace la solicitud podría quitarle el acceso a la persona desde Usuarios: necesita
     * {@code CONFIGURACION:USUARIOS} y, si la persona tiene el rol Administrador, ser también administradora activa. No
     * comprueba que quede otra administradora: eso lo hace {@link #exigirOtraAdministradora} cuando se va a quitar.
     */
    public boolean puedeQuitarAcceso(UUID usuarioId) {
        UUID rol = bloquearRol();
        if (!UsuarioActual.permisos().contains(GESTIONAR_USUARIOS)) {
            return false;
        }
        return !usuariosRoles.usuariosConRol(rol).contains(usuarioId) || activas(rol).contains(UsuarioActual.requerido());
    }

    /**
     * Comprueba que quien hace la solicitud puede vincular o desvincular de un empleado a esas personas: si alguna tiene
     * el rol Administrador, debe ser administradora activa. Si no, podría dejar vinculada a una administradora para que
     * otra persona, al cesar a ese empleado, le quitara el acceso.
     */
    public void comprobarVinculo(UUID actual, UUID nuevo) {
        UUID rol = bloquearRol();
        java.util.Collection<UUID> conRol = usuariosRoles.usuariosConRol(rol);
        if (actual != null && conRol.contains(actual) || nuevo != null && conRol.contains(nuevo)) {
            exigirAdministradora(rol);
        }
    }

    /** Comprueba que a la empresa le queda una administradora activa si la persona pierde su acceso. */
    public void exigirOtraAdministradora(UUID usuarioId) {
        exigirOtra(bloquearRol(), usuarioId);
    }

    /**
     * Toma el turno para cambiar el acceso o los roles de alguien. Lo que se lea después, en la misma transacción, ya
     * no lo cambia otra solicitud.
     */
    public void tomarTurno() {
        bloquearRol();
    }

    private UUID bloquearRol() {
        return roles.bloquearPorNombre(Rol.ADMINISTRADOR).map(Rol::getId)
                .orElseThrow(() -> new IllegalStateException("La empresa no tiene el rol Administrador"));
    }

    /** Quien edita roles puede ampliar el suyo: dar uno de estos roles equivale a dar todos los permisos. */
    private boolean editanRoles(Set<UUID> rolIds) {
        return !rolIds.isEmpty() && !roles.conPermiso(rolIds, EDITAR_ROLES).isEmpty();
    }

    private Set<UUID> activas(UUID rol) {
        Set<UUID> activas = new HashSet<>(usuariosRoles.usuariosConRol(rol));
        activas.retainAll(cuentas.usuariosActivos(ContextoEmpresa.requerida()));
        return activas;
    }

    private void exigirAdministradora(UUID rol) {
        if (!activas(rol).contains(UsuarioActual.requerido())) {
            throw ErrorNegocio.accesoDenegado("SOLO_ADMINISTRADOR",
                    "Solo una persona con el rol Administrador puede dar o quitar ese rol, desactivar a quien lo "
                            + "tiene, o dar o devolver un rol que permite editar roles");
        }
    }

    /** Solo actúa si la persona es administradora activa: una empresa que ya no tiene ninguna puede corregirse. */
    private void exigirOtra(UUID rol, UUID usuarioId) {
        if (activas(rol).equals(Set.of(usuarioId))) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "ULTIMO_ADMINISTRADOR",
                    "Es la única persona administradora activa de la empresa: nombre antes a otra");
        }
    }
}
