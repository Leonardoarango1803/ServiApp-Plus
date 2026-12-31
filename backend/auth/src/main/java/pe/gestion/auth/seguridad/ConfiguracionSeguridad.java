package pe.gestion.auth.seguridad;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.RolesApi;
import pe.gestion.compartido.error.RespuestaProblema;
import pe.gestion.compartido.seguridad.UsuarioActual;

/**
 * Seguridad del servicio web: tokens JWT RS256 sin estado. Cualquier módulo (o un servicio
 * externo en el futuro) valida el token solo con la clave pública.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@EnableConfigurationProperties({PropiedadesSeguridad.Jwt.class, PropiedadesSeguridad.Auth.class,
        PropiedadesSeguridad.Operador.class, PropiedadesSeguridad.Sesion.class, PropiedadesSeguridad.Contrasena.class,
        PropiedadesSeguridad.Recuperacion.class})
class ConfiguracionSeguridad {

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    ClavesJwt clavesJwt(PropiedadesSeguridad.Jwt propiedades) {
        return ClavesJwt.desde(propiedades);
    }

    @Bean
    JwtDecoder jwtDecoder(ClavesJwt claves, EstadoOperadores operadores, EstadoMembresias membresias) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(claves.publica()).build();
        // Un token de plataforma deja de servir en cuanto su operador se desactiva o cambia de rol, y uno de empresa en
        // cuanto la membresía se desactiva o cambian los permisos del usuario.
        decoder.setJwtValidator(new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                org.springframework.security.oauth2.jwt.JwtValidators.createDefault(), operadores.validador(),
                membresias.validador()));
        return decoder;
    }

    @Bean
    JwtEncoder jwtEncoder(ClavesJwt claves) {
        RSAKey clave = new RSAKey.Builder(claves.publica()).privateKey(claves.privada()).keyID("gestion").build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(clave)));
    }

    static Converter<Jwt, AbstractAuthenticationToken> convertidor() {
        return jwt -> {
            List<GrantedAuthority> autoridades = new ArrayList<>();
            List<String> permisos = jwt.getClaimAsStringList(UsuarioActual.CLAIM_PERMISOS);
            if (permisos != null) {
                // Las autoridades de la plataforma salen solo de los claims del operador, nunca de los permisos.
                permisos.stream().filter(p -> !RolesApi.reservado(p))
                        .forEach(p -> autoridades.add(new SimpleGrantedAuthority(p)));
            }
            if (Boolean.TRUE.equals(jwt.getClaimAsBoolean(UsuarioActual.CLAIM_PLATAFORMA))) {
                autoridades.add(new SimpleGrantedAuthority(UsuarioActual.AUTORIDAD_PLATAFORMA));
                String rol = jwt.getClaimAsString(UsuarioActual.CLAIM_ROL_OPERADOR);
                if (rol != null) {
                    autoridades.add(new SimpleGrantedAuthority(UsuarioActual.AUTORIDAD_PLATAFORMA + ":" + rol));
                }
            }
            return new JwtAuthenticationToken(jwt, autoridades, jwt.getSubject());
        };
    }

    /** Las rutas públicas de la tienda web ignoran cualquier token: la empresa sale de la dirección. */
    static BearerTokenResolver resolutorToken() {
        DefaultBearerTokenResolver normal = new DefaultBearerTokenResolver();
        return req -> req.getRequestURI().startsWith("/api/v1/publico/") ? null : normal.resolve(req);
    }

    /**
     * Rutas de gestión ({@code /actuator}): sin autenticación ni sesión. En el puerto de gestión solo están expuestas
     * las sondas y las métricas (lo protege que escuche en local o en una red interna); en el puerto de la API no hay
     * ninguna, así que cualquier ruta de gestión responde 404 sin pedir token.
     */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    SecurityFilterChain cadenaGestion(HttpSecurity http,
                                      @Value("${management.endpoints.web.base-path:/actuator}") String base)
            throws Exception {
        http.securityMatcher(base, base + "/**")
                .csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .authorizeHttpRequests(a -> a.anyRequest().permitAll());
        return http.build();
    }

    @Bean
    SecurityFilterChain cadenaSeguridad(HttpSecurity http, ObjectMapper mapper) throws Exception {
        AuthenticationEntryPoint sinAutenticar = (req, res, ex) -> RespuestaProblema.escribir(res, mapper,
                HttpStatus.UNAUTHORIZED, "NO_AUTORIZADO", "Token de acceso ausente, inválido o vencido");
        AccessDeniedHandler denegado = (req, res, ex) -> RespuestaProblema.escribir(res, mapper,
                HttpStatus.FORBIDDEN, "PERMISO_DENEGADO", "No tiene permiso para esta operación");

        http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/sesiones", "/api/v1/auth/sesiones/renovacion",
                                "/api/v1/auth/sesiones/cierre", "/api/v1/auth/invitaciones/consulta",
                                "/api/v1/auth/invitaciones/aceptacion",
                                "/api/v1/auth/clave-inicial", "/api/v1/auth/contrasena",
                                "/api/v1/auth/recuperacion",
                                "/api/v1/registro").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/registro/**").permitAll()
                        .requestMatchers("/api/v1/publico/**").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error").permitAll()
                        .requestMatchers("/api/v1/plataforma/**").hasAuthority(UsuarioActual.AUTORIDAD_PLATAFORMA)
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .bearerTokenResolver(resolutorToken())
                        .jwt(j -> j.jwtAuthenticationConverter(convertidor()))
                        .authenticationEntryPoint(sinAutenticar)
                        .accessDeniedHandler(denegado))
                .exceptionHandling(e -> e.authenticationEntryPoint(sinAutenticar).accessDeniedHandler(denegado));
        return http.build();
    }

    /** Crea la cuenta de operador de la plataforma si se configuró. */
    @Bean
    ApplicationRunner crearOperador(PropiedadesSeguridad.Operador operador, CuentasApi cuentas) {
        return args -> {
            if (!operador.correo().isBlank() && !operador.clave().isBlank()) {
                cuentas.asegurarOperador(operador.correo(), operador.clave());
            }
        };
    }
}
