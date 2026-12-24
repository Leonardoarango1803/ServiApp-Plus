package pe.gestion.compartido.seguridad;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/** Acceso al usuario autenticado de la petición actual. */
public final class UsuarioActual {

    public static final String CLAIM_EMPRESA = "emp";
    public static final String CLAIM_PERMISOS = "permisos";
    public static final String CLAIM_PLATAFORMA = "plataforma";
    public static final String AUTORIDAD_PLATAFORMA = "PLATAFORMA";
    public static final String CLAIM_ROL_OPERADOR = "rolOperador";
    public static final String CLAIM_SOPORTE = "soporte";
    public static final String CLAIM_SOPORTE_MODO = "soporteModo";
    /** Versión de la membresía con que se emitió un token de empresa; debe seguir siendo la vigente. */
    public static final String CLAIM_VERSION_MEMBRESIA = "mv";
    public static final String ROL_ADMIN = "ADMIN";
    public static final String ROL_SOPORTE = "SOPORTE";
    public static final String ROL_VENTAS = "VENTAS";

    private UsuarioActual() {}

    private static Optional<Jwt> jwt() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a != null && a.getPrincipal() instanceof Jwt jwt) {
            return Optional.of(jwt);
        }
        return Optional.empty();
    }

    public static Optional<UUID> id() {
        return jwt().map(j -> UUID.fromString(j.getSubject()));
    }

    public static UUID requerido() {
        return id().orElseThrow(() -> new IllegalStateException("No hay usuario autenticado"));
    }

    public static Optional<UUID> empresaId() {
        return jwt().map(j -> j.getClaimAsString(CLAIM_EMPRESA)).map(UUID::fromString);
    }

    /** Id del acceso de soporte si el token es de soporte. */
    public static Optional<UUID> accesoSoporte() {
        return jwt().map(j -> j.getClaimAsString(CLAIM_SOPORTE)).map(UUID::fromString);
    }

    public static Optional<String> modoSoporte() {
        return jwt().map(j -> j.getClaimAsString(CLAIM_SOPORTE_MODO));
    }

    public static Optional<String> rolOperador() {
        return jwt().map(j -> j.getClaimAsString(CLAIM_ROL_OPERADOR));
    }

    public static Set<String> permisos() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null) return Set.of();
        return a.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }
}
