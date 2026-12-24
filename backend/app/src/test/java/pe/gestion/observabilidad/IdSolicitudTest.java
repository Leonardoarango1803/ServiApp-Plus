package pe.gestion.observabilidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;

/** Identificador de la solicitud en la cabecera X-Id-Solicitud y en los errores (tarea 5.4). */
class IdSolicitudTest extends PruebaObservabilidad {

    private static final String UUID_TEXTO = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private JsonNode cuerpo(MockHttpServletResponse r) throws Exception {
        return mapper.readTree(r.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static MockHttpServletRequestBuilder desde(String ip, MockHttpServletRequestBuilder peticion) {
        return peticion.with(req -> {
            req.setRemoteAddr(ip);
            return req;
        });
    }

    @Test
    void unErrorLlevaElIdEnLaCabeceraYEnElCuerpo() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        MockHttpServletResponse r = mvc(get("/api/v1/no-existe"), e.token()).getResponse();
        assertThat(r.getStatus()).isEqualTo(404);
        String id = r.getHeader("X-Id-Solicitud");
        assertThat(id).matches(UUID_TEXTO);
        assertThat(cuerpo(r).path("idSolicitud").asText()).isEqualTo(id);

        // También por HTTP real, en los errores de seguridad (401) y en los de un filtro (403).
        HttpResponse<String> real = http(puertoApi, "/api/v1/productos");
        assertThat(real.statusCode()).isEqualTo(401);
        String idReal = real.headers().firstValue("X-Id-Solicitud").orElseThrow();
        assertThat(mapper.readTree(real.body()).path("idSolicitud").asText()).isEqualTo(idReal);

        MockHttpServletResponse sinEmpresa = mvc(get("/api/v1/productos"),
                login(e.adminCorreo(), CLAVE).texto("tokenAcceso")).getResponse();
        assertThat(sinEmpresa.getStatus()).isEqualTo(403);
        assertThat(cuerpo(sinEmpresa).path("idSolicitud").asText()).isEqualTo(sinEmpresa.getHeader("X-Id-Solicitud"));

        // Un error inesperado (500) y una respuesta correcta también llevan su id.
        MockHttpServletResponse inesperado = fallo(e.token()).getResponse();
        assertThat(inesperado.getStatus()).isEqualTo(500);
        assertThat(cuerpo(inesperado).path("codigo").asText()).isEqualTo("ERROR_INTERNO");
        assertThat(cuerpo(inesperado).path("detail").asText()).doesNotContain("Falla de prueba");
        assertThat(cuerpo(inesperado).path("idSolicitud").asText()).isEqualTo(inesperado.getHeader("X-Id-Solicitud"));
        assertThat(mvc(get(RUTA_OK), e.token()).getResponse().getHeader("X-Id-Solicitud")).matches(UUID_TEXTO);
    }

    @Test
    void unClienteCualquieraNoEligeSuId() {
        MockHttpServletResponse r = mvc(desde("203.0.113.9", get("/api/v1/no-existe").header("X-Request-Id", "abc")),
                null).getResponse();
        assertThat(r.getHeader("X-Id-Solicitud")).isNotEqualTo("abc").matches(UUID_TEXTO);
        // Aunque el formato sea válido, si no viene de un proxy confiable se genera otro.
        MockHttpServletResponse otro = mvc(desde("203.0.113.9",
                get("/api/v1/no-existe").header("X-Request-Id", "7f3c2a1b-9d4e")), null).getResponse();
        assertThat(otro.getHeader("X-Id-Solicitud")).isNotEqualTo("7f3c2a1b-9d4e").matches(UUID_TEXTO);
    }

    @Test
    void unProxyConfiableConservaSuId() throws Exception {
        MockHttpServletResponse r = mvc(desde("127.0.0.1",
                get("/api/v1/no-existe").header("X-Request-Id", "7f3c2a1b-9d4e")), null).getResponse();
        assertThat(r.getHeader("X-Id-Solicitud")).isEqualTo("7f3c2a1b-9d4e");
        assertThat(cuerpo(r).path("idSolicitud").asText()).isEqualTo("7f3c2a1b-9d4e");
        // Del proxy confiable, un valor fuera del formato tampoco se usa.
        for (String invalido : new String[] {"abc", "id con espacios", "x".repeat(65), "7f3c2a1b_9d4e"}) {
            MockHttpServletResponse otro = mvc(desde("127.0.0.1",
                    get("/api/v1/no-existe").header("X-Request-Id", invalido)), null).getResponse();
            assertThat(otro.getHeader("X-Id-Solicitud")).as(invalido).matches(UUID_TEXTO);
        }
    }
}
