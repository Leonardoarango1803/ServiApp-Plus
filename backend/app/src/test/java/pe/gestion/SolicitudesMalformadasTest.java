package pe.gestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.test.web.servlet.MvcResult;

import pe.gestion.compartido.error.ManejadorErrores;
import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio corregir-hallazgos-bajos-seguridad, tarea 8.3: una solicitud mal formada responde un texto fijo, con el campo
 * cuando se conoce, y sin el mensaje interno del intérprete.
 */
class SolicitudesMalformadasTest extends PruebaIntegracion {

    /** Lista cerrada de prueba: ninguna solicitud del sistema recibe hoy un enum en el cuerpo. */
    enum EstadoPrueba { PENDIENTE, ENTREGADO }

    record CambioEstado(EstadoPrueba estado) {}

    /** Respuesta y texto crudo de una solicitud con un cuerpo JSON tal cual, sin serializarlo. */
    private record Cruda(int estado, String texto) {}

    private Cruda putCrudo(String url, String token, String cuerpo) throws Exception {
        MvcResult r = mvc.perform(put(url).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andReturn();
        return new Cruda(r.getResponse().getStatus(), r.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    /** El texto no trae detalles del intérprete, ni nombres de clases o paquetes Java. */
    private static void sinDetallesInternos(String texto) {
        assertThat(texto).doesNotContain("java.", "com.fasterxml", "pe.gestion", "Exception", "JSON parse error",
                "line:", "column:", "Source:", "Unexpected");
    }

    @Test
    void valorFueraDeUnaListaCerrada() {
        Throwable jackson = catchThrowable(() -> mapper.readValue("{\"estado\":\"ENTREGAD\"}", CambioEstado.class));
        assertThat(jackson).as("el intérprete rechaza el valor").isNotNull();
        HttpMessageNotReadableException e = new HttpMessageNotReadableException("JSON parse error: "
                + jackson.getMessage(), jackson, new MockHttpInputMessage(new byte[0]));

        ResponseEntity<ProblemDetail> r = new ManejadorErrores().malformado(e);
        assertThat(r.getStatusCode().value()).isEqualTo(400);
        assertThat(r.getBody()).isNotNull();
        assertThat(r.getBody().getProperties()).containsEntry("codigo", "SOLICITUD_INVALIDA")
                .containsEntry("campo", "estado");
        assertThat(r.getBody().getDetail()).isEqualTo(ManejadorErrores.SOLICITUD_INVALIDA);
        sinDetallesInternos(String.valueOf(r.getBody()));
        assertThat(String.valueOf(r.getBody())).doesNotContain("EstadoPrueba", "ENTREGAD\"");
    }

    @Test
    void jsonRoto() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        Cruda r = putCrudo("/api/v1/parametros/MONEDA", e.token(), "{\"valor\": \"USD\"");
        assertThat(r.estado()).isEqualTo(400);
        assertThat(mapper.readTree(r.texto()).path("codigo").asText()).isEqualTo("SOLICITUD_INVALIDA");
        assertThat(mapper.readTree(r.texto()).path("detail").asText()).isEqualTo(ManejadorErrores.SOLICITUD_INVALIDA);
        sinDetallesInternos(r.texto());
    }

    @Test
    void parametroDeTipoEquivocado() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta r = get_("/api/v1/parametros/MONEDA?sedeId=abc", e.token());
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.codigo()).isEqualTo("SOLICITUD_INVALIDA");
        assertThat(r.texto("detail")).isEqualTo(ManejadorErrores.SOLICITUD_INVALIDA);
        assertThat(r.texto("campo")).isEqualTo("sedeId");
        sinDetallesInternos(r.cuerpo().toString());
        assertThat(r.cuerpo().toString()).doesNotContain("UUID");
    }

    @Test
    void campoDelCuerpoDeTipoEquivocado() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta r = put_("/api/v1/parametros/MONEDA", e.token(), Map.of("valor", "USD", "sedeId", "abc"));
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.codigo()).isEqualTo("SOLICITUD_INVALIDA");
        assertThat(r.texto("campo")).isEqualTo("sedeId");
        sinDetallesInternos(r.cuerpo().toString());
        assertThat(r.cuerpo().toString()).doesNotContain("UUID");
    }
}
