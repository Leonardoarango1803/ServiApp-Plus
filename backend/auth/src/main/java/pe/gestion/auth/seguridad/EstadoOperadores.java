package pe.gestion.auth.seguridad;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.auth.control.UsuarioRepositorio;
import pe.gestion.compartido.seguridad.UsuarioActual;

/**
 * Estado vigente de los operadores de la plataforma, para rechazar el token de un operador desactivado o con otro
 * rol antes de que venza. Guarda el estado 10 s por cuenta y se vacía después del commit de cada cambio.
 */
@Component
public class EstadoOperadores {

    /** Estado de una cuenta: si es un operador activo y con qué rol. */
    record Estado(boolean operadorActivo, String rol) {}

    private final UsuarioRepositorio usuarios;
    private final Cache<UUID, Estado> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(10))
            .maximumSize(10_000)
            .build();

    public EstadoOperadores(UsuarioRepositorio usuarios) {
        this.usuarios = usuarios;
    }

    Estado estado(UUID usuarioId) {
        return cache.get(usuarioId, id -> usuarios.findById(id)
                .map(u -> new Estado(u.isActivo() && u.isOperador(), u.getRolOperador()))
                .orElse(new Estado(false, null)));
    }

    /** Si el token de plataforma sigue respaldado por un operador activo con el mismo rol. */
    public boolean vigente(UUID usuarioId, String rol) {
        Estado e = estado(usuarioId);
        return e.operadorActivo() && Objects.equals(e.rol(), rol);
    }

    /** Vacía el estado de la cuenta después del commit, para que una lectura concurrente no guarde el anterior. */
    public void invalidarTrasCommit(UUID usuarioId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cache.invalidate(usuarioId);
                }
            });
        } else {
            cache.invalidate(usuarioId);
        }
    }

    /** Validador de los tokens con el claim de plataforma: falla con {@code invalid_token} (401). */
    OAuth2TokenValidator<Jwt> validador() {
        OAuth2Error error = new OAuth2Error("invalid_token",
                "El operador ya no está activo o cambió de rol; inicie sesión de nuevo", null);
        return jwt -> {
            if (!Boolean.TRUE.equals(jwt.getClaimAsBoolean(UsuarioActual.CLAIM_PLATAFORMA))) {
                return OAuth2TokenValidatorResult.success();
            }
            Optional<UUID> id;
            try {
                id = Optional.ofNullable(jwt.getSubject()).map(UUID::fromString);
            } catch (IllegalArgumentException e) {
                id = Optional.empty();
            }
            boolean ok = id.isPresent() && vigente(id.get(), jwt.getClaimAsString(UsuarioActual.CLAIM_ROL_OPERADOR));
            return ok ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(error);
        };
    }
}
