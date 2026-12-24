package pe.gestion.auth.servicio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import pe.gestion.auth.RolesApi;
import pe.gestion.auth.control.Usuario;
import pe.gestion.auth.seguridad.PropiedadesSeguridad;
import pe.gestion.compartido.seguridad.UsuarioActual;

/** Emite tokens de acceso JWT y genera tokens de renovación opacos. */
@Component
public class EmisorTokens {

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final JwtEncoder encoder;
    private final PropiedadesSeguridad.Jwt propiedades;

    EmisorTokens(JwtEncoder encoder, PropiedadesSeguridad.Jwt propiedades) {
        this.encoder = encoder;
        this.propiedades = propiedades;
    }

    /** Permisos de empresa que van al token: nunca los del espacio reservado de la plataforma. */
    static List<String> deEmpresa(Set<String> permisos) {
        return permisos.stream().filter(p -> !RolesApi.reservado(p)).sorted().toList();
    }

    String acceso(Usuario usuario, UUID empresaId, Set<String> permisos, int versionMembresia) {
        Instant ahora = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("gestion")
                .subject(usuario.getId().toString())
                .issuedAt(ahora)
                .expiresAt(ahora.plus(propiedades.duracionAcceso()))
                .claim("correo", usuario.getCorreo())
                .claim(UsuarioActual.CLAIM_PLATAFORMA, usuario.isOperador())
                .claim(UsuarioActual.CLAIM_PERMISOS, deEmpresa(permisos));
        if (usuario.isOperador() && usuario.getRolOperador() != null) {
            claims.claim(UsuarioActual.CLAIM_ROL_OPERADOR, usuario.getRolOperador());
        }
        if (empresaId != null) {
            claims.claim(UsuarioActual.CLAIM_EMPRESA, empresaId.toString());
            claims.claim(UsuarioActual.CLAIM_VERSION_MEMBRESIA, versionMembresia);
        }
        JwsHeader cabecera = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(cabecera, claims.build())).getTokenValue();
    }

    /** Token de soporte: de la empresa, sin acceso a la plataforma, válido hasta el fin del acceso. */
    public String soporte(Usuario operador, UUID empresaId, Set<String> permisos, UUID accesoId, String modo,
                          Instant expira) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("gestion")
                .subject(operador.getId().toString())
                .issuedAt(Instant.now())
                .expiresAt(expira)
                .claim("correo", operador.getCorreo())
                .claim(UsuarioActual.CLAIM_PLATAFORMA, false)
                .claim(UsuarioActual.CLAIM_PERMISOS, deEmpresa(permisos))
                .claim(UsuarioActual.CLAIM_EMPRESA, empresaId.toString())
                .claim(UsuarioActual.CLAIM_SOPORTE, accesoId.toString())
                .claim(UsuarioActual.CLAIM_SOPORTE_MODO, modo)
                .build();
        JwsHeader cabecera = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
    }

    long segundosAcceso() {
        return propiedades.duracionAcceso().toSeconds();
    }

    Instant expiracionRenovacion() {
        return Instant.now().plus(propiedades.duracionRenovacion());
    }

    public static String tokenAleatorio() {
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String token) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
