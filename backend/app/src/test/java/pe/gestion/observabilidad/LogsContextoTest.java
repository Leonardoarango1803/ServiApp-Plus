package pe.gestion.observabilidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.logging.logback.StructuredLogEncoder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.JsonNode;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;

/** Logs con el contexto de la solicitud y formato configurable (tarea 5.5). */
@ExtendWith(OutputCaptureExtension.class)
class LogsContextoTest extends PruebaObservabilidad {

    @Test
    void elErrorDeUnaEmpresaQuedaEnElLogConSolicitudEmpresaYUsuario(CapturedOutput salida) throws Exception {
        EmpresaPrueba a = nuevaEmpresa();
        UUID usuario = usuarioDe(a.token());

        MockHttpServletResponse r = fallo(a.token()).getResponse();
        assertThat(r.getStatus()).isEqualTo(500);
        String id = r.getHeader("X-Id-Solicitud");
        assertThat(id).isNotBlank();

        String linea = salida.getOut().lines().filter(l -> l.contains("Error inesperado")).filter(l -> l.contains(id))
                .findFirst().orElseThrow(() -> new AssertionError("No se registró el error:\n" + salida.getOut()));
        assertThat(linea).contains("[" + id + "]").contains("emp=" + a.id()).contains("usr=" + usuario)
                .contains("GET " + RUTA_FALLO);
        // Formato por defecto (LOG_FORMATO vacío): texto, no JSON.
        assertThat(linea).doesNotStartWith("{");
        // Ni el token ni la cabecera Authorization llegan al log.
        assertThat(salida.getAll()).doesNotContain(a.token()).doesNotContain("Bearer ");
    }

    @Test
    void conFormatoEcsCadaLineaEsJson() throws Exception {
        LoggerContext contexto = new LoggerContext();
        Environment entorno = new MockEnvironment().withProperty("spring.application.name", "gestion");
        contexto.putObject(Environment.class.getName(), entorno);
        StructuredLogEncoder encoder = new StructuredLogEncoder();
        encoder.setContext(contexto);
        encoder.setFormat("ecs");
        encoder.start();

        LoggingEvent evento = new LoggingEvent(getClass().getName(), contexto.getLogger("pe.gestion.prueba"),
                Level.ERROR, "Error inesperado en GET /api/v1/x", null, null);
        evento.setMDCPropertyMap(Map.of("solicitud", "7f3c2a1b-9d4e", "empresa", "E1", "usuario", "U1"));
        String texto = new String(encoder.encode(evento), StandardCharsets.UTF_8).strip();

        assertThat(texto.lines()).hasSize(1);
        JsonNode json = mapper.readTree(texto);
        assertThat(json.path("@timestamp").asText()).isNotBlank();
        assertThat(json.path("log").path("level").asText().isBlank() ? json.path("log.level").asText()
                : json.path("log").path("level").asText()).isEqualTo("ERROR");
        assertThat(json.path("message").asText()).isEqualTo("Error inesperado en GET /api/v1/x");
        assertThat(json.path("solicitud").asText()).isEqualTo("7f3c2a1b-9d4e");
        assertThat(json.path("empresa").asText()).isEqualTo("E1");
        assertThat(json.path("usuario").asText()).isEqualTo("U1");
        encoder.stop();
    }
}
