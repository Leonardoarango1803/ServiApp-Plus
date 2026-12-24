package pe.gestion.auth.seguridad;

import java.time.Duration;
import java.util.UUID;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.auth.control.Membresia;
import pe.gestion.auth.control.MembresiaRepositorio;
import pe.gestion.compartido.persistencia.TrasCommit;
import pe.gestion.compartido.seguridad.UsuarioActual;

/**
 * Estado vigente de las membresías, para rechazar el token de empresa de un usuario desactivado o cuyos permisos
 * cambiaron antes de que venza. Guarda el estado 10 s por usuario y empresa, y se vacía después del commit de cada
 * cambio.
 */
@Component
public class EstadoMembresias {

    /** Estado de una membresía: si está activa y en qué versión. */
    record Estado(boolean activa, int version) {}

    private static final Estado SIN_MEMBRESIA = new Estado(false, -1);

    private final MembresiaRepositorio membresias;
    private final Cache<Membresia.Clave, Estado> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(10))
            .maximumSize(50_000)
            .build();

    public EstadoMembresias(MembresiaRepositorio membresias) {
        this.membresias = membresias;
    }

    Estado estado(UUID usuarioId, UUID empresaId) {
        return cache.get(new Membresia.Clave(usuarioId, empresaId), clave -> membresias.findById(clave)
                .map(m -> new Estado(m.isActivo(), m.getVersion()))
                .orElse(SIN_MEMBRESIA));
    }

    /** Si el token de empresa sigue respaldado por una membresía activa en la misma versión. */
    public boolean vigente(UUID usuarioId, UUID empresaId, int version) {
        Estado e = estado(usuarioId, empresaId);
        return e.activa() && e.version() == version;
    }

    /** Vacía el estado después del commit, para que una lectura concurrente no guarde el anterior. */
    public void invalidarTrasCommit(UUID usuarioId, UUID empresaId) {
        Membresia.Clave clave = new Membresia.Clave(usuarioId, empresaId);
        TrasCommit.ejecutar(() -> cache.invalidate(clave));
    }

    /**
     * Validador de los tokens de empresa: falla con {@code invalid_token} (401). Los tokens de soporte no tienen
     * membresía y los controla su acceso de soporte; un token sin versión cuenta como la versión 0.
     */
    OAuth2TokenValidator<Jwt> validador() {
        OAuth2Error error = new OAuth2Error("invalid_token",
                "La membresía en la empresa cambió o ya no está activa; renueve la sesión", null);
        return jwt -> {
            String empresa = jwt.getClaimAsString(UsuarioActual.CLAIM_EMPRESA);
            if (empresa == null || jwt.getClaimAsString(UsuarioActual.CLAIM_SOPORTE) != null) {
                return OAuth2TokenValidatorResult.success();
            }
            UUID usuarioId;
            UUID empresaId;
            try {
                usuarioId = UUID.fromString(jwt.getSubject());
                empresaId = UUID.fromString(empresa);
            } catch (RuntimeException e) {
                return OAuth2TokenValidatorResult.failure(error);
            }
            Object v = jwt.getClaims().get(UsuarioActual.CLAIM_VERSION_MEMBRESIA);
            int version = v instanceof Number n ? n.intValue() : 0;
            return vigente(usuarioId, empresaId, version)
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(error);
        };
    }
}
