package pe.gestion.auth.seguridad;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Propiedades de seguridad (app.jwt, app.auth, app.sesion, app.plataforma.operador). */
public final class PropiedadesSeguridad {

    private PropiedadesSeguridad() {}

    @ConfigurationProperties("app.jwt")
    public record Jwt(
            @DefaultValue("") String clavePrivada,
            @DefaultValue("") String clavePublica,
            @DefaultValue("15m") Duration duracionAcceso,
            @DefaultValue("7d") Duration duracionRenovacion) {}

    @ConfigurationProperties("app.auth")
    public record Auth(
            @DefaultValue("5") int maxIntentos,
            @DefaultValue("15m") Duration bloqueo,
            @DefaultValue("30") int solicitudesPorMinutoIp) {}

    /** Vigencia del primer acceso y página que recibe el enlace para crear la contraseña (se le añade ?token=...). */
    @ConfigurationProperties("app.auth.contrasena")
    public record Contrasena(@DefaultValue("72h") Duration vigencia, @DefaultValue("") String urlEnlace) {}

    /** Vigencia de los enlaces de recuperación y cuántos se envían como máximo a una cuenta en una hora. */
    @ConfigurationProperties("app.auth.recuperacion")
    public record Recuperacion(@DefaultValue("1h") Duration vigencia, @DefaultValue("3") int maximoPorHora) {}

    /** La cookie de sesión solo viaja por HTTPS; se apaga únicamente en desarrollo. */
    @ConfigurationProperties("app.sesion")
    public record Sesion(@DefaultValue("true") boolean cookieSegura) {}

    @ConfigurationProperties("app.plataforma.operador")
    public record Operador(@DefaultValue("") String correo, @DefaultValue("") String clave) {}
}
