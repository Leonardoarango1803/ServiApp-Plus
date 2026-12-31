package pe.gestion.auth.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;

/** Cambio corregir-hallazgos-altos-seguridad, tarea 2.3: rutas que cubre el límite por IP. */
class LimitadorRutasTest {

    private final LimitadorSolicitudesIp limitador =
            new LimitadorSolicitudesIp(new PropiedadesSeguridad.Auth(5, Duration.ofMinutes(15), 2), new ObjectMapper());

    private int estado(String metodo, String uri, String ip) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(metodo, uri);
        req.setRemoteAddr(ip);
        MockHttpServletResponse res = new MockHttpServletResponse();
        limitador.doFilter(req, res, new MockFilterChain());
        return res.getStatus();
    }

    @Test
    void registroPublicoEntraAlLimite() throws Exception {
        assertThat(estado("POST", "/api/v1/registro", "10.0.0.1")).isEqualTo(200);
        assertThat(estado("POST", "/api/v1/registro", "10.0.0.1")).isEqualTo(200);
        assertThat(estado("POST", "/api/v1/registro", "10.0.0.1")).isEqualTo(429);
        // La consulta del estado de un registro no consume el cupo.
        assertThat(estado("GET", "/api/v1/registro/123", "10.0.0.1")).isEqualTo(200);
    }

    @Test
    void rutaCodificadaNoEvitaElLimite() throws Exception {
        assertThat(estado("POST", "/api/v1/auth/sesiones", "10.0.0.2")).isEqualTo(200);
        assertThat(estado("POST", "/api/v1/auth/sesiones", "10.0.0.2")).isEqualTo(200);
        assertThat(estado("POST", "/api/v1/auth/%73esiones", "10.0.0.2")).isEqualTo(429);
        assertThat(estado("POST", "/api/v1/registr%6F", "10.0.0.2")).isEqualTo(429);
        assertThat(estado("POST", "/api/v1/auth/invitaciones/aceptacion", "10.0.0.2")).isEqualTo(429);
        assertThat(estado("POST", "/api/v1/auth/invitaciones/consulta", "10.0.0.2")).isEqualTo(429);
    }

    @Test
    void otrasRutasNoSeLimitan() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(estado("GET", "/api/v1/productos", "10.0.0.3")).isEqualTo(200);
            assertThat(estado("GET", "/api/v1/mis-empresas/123/marca", "10.0.0.3")).isEqualTo(200);
        }
    }
}
