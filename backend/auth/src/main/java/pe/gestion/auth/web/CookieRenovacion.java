package pe.gestion.auth.web;

import java.time.Duration;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import pe.gestion.auth.seguridad.PropiedadesSeguridad;

/**
 * Cookie con el token de renovación. La página no puede leerla, solo viaja a las rutas de sesión y el navegador no la
 * envía si la solicitud nace en otro sitio.
 */
@Component
class CookieRenovacion {

    static final String NOMBRE = "serviapp_renovacion";
    private static final String RUTA = "/api/v1/auth/sesiones";

    private final Duration duracion;
    private final boolean segura;

    CookieRenovacion(PropiedadesSeguridad.Jwt jwt, PropiedadesSeguridad.Sesion sesion) {
        this.duracion = jwt.duracionRenovacion();
        this.segura = sesion.cookieSegura();
    }

    String con(String token) {
        return cookie(token, duracion);
    }

    String borrada() {
        return cookie("", Duration.ZERO);
    }

    private String cookie(String valor, Duration vida) {
        return ResponseCookie.from(NOMBRE, valor).httpOnly(true).secure(segura).sameSite("Strict").path(RUTA)
                .maxAge(vida).build().toString();
    }
}
