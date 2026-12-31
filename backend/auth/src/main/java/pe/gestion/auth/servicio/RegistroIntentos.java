package pe.gestion.auth.servicio;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import pe.gestion.auth.control.Usuario;
import pe.gestion.auth.control.UsuarioRepositorio;
import pe.gestion.auth.seguridad.PropiedadesSeguridad;
import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Bloqueo temporal por intentos fallidos, compartido por el inicio de sesión y el registro público con una cuenta
 * existente. Quien lo usa corre en una transacción de control que no se revierte ante {@link ErrorNegocio}, para que
 * el fallo contado se guarde aunque la operación responda con error. No abre una transacción propia: pedir una
 * segunda conexión por intento agotaría el pool bajo intentos en paralelo.
 */
@Component
public class RegistroIntentos {

    private final UsuarioRepositorio usuarios;
    private final PropiedadesSeguridad.Auth propiedades;

    RegistroIntentos(UsuarioRepositorio usuarios, PropiedadesSeguridad.Auth propiedades) {
        this.usuarios = usuarios;
        this.propiedades = propiedades;
    }

    /** Responde 423 CUENTA_BLOQUEADA si la cuenta está bloqueada, aun antes de comprobar la clave. */
    public void exigirNoBloqueada(Usuario usuario) {
        if (usuario.bloqueado(OffsetDateTime.now(ZoneOffset.UTC))) {
            throw new ErrorNegocio(HttpStatus.LOCKED, "CUENTA_BLOQUEADA",
                    "La cuenta está bloqueada temporalmente por intentos fallidos");
        }
    }

    /** Si la cuenta está bloqueada ahora mismo por intentos fallidos. */
    public boolean bloqueada(Usuario usuario) {
        return usuario.bloqueado(OffsetDateTime.now(ZoneOffset.UTC));
    }

    /** Cuenta un intento fallido con una sola sentencia atómica. */
    public void registrarFallo(UUID usuarioId) {
        OffsetDateTime hasta = OffsetDateTime.now(ZoneOffset.UTC).plus(propiedades.bloqueo());
        usuarios.registrarFallo(usuarioId, propiedades.maxIntentos(), hasta);
    }

    /** Reinicia el contador con una sola sentencia, que no toca otro dato de la cuenta. */
    public void registrarExito(UUID usuarioId) {
        usuarios.reiniciarIntentos(usuarioId);
    }
}
