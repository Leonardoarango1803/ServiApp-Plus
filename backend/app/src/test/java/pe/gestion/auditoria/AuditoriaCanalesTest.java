package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.mesaayuda.PruebaMesaAyuda;

/**
 * Cambio auditoria-y-observabilidad, tarea 3.6: conexión, cambio de credenciales, activación y desactivación del
 * WhatsApp de la mesa de ayuda. Los tokens y secretos solo figuran como cambiados, nunca con sus valores.
 */
class AuditoriaCanalesTest extends PruebaMesaAyuda {

    private static final String NUEVO_TOKEN = "EAAGotroTokenNuevo9911";

    private List<Map<String, Object>> acciones(String codigo) {
        return filas(baseDe(e.id()), "SELECT modulo, recurso_tipo, recurso_id, sede_id, cambios::text AS cambios,"
                + " detalle::text AS detalle, a::text AS fila FROM auditoria a WHERE accion = '" + codigo
                + "' ORDER BY fecha");
    }

    private JsonNode json(Object texto) {
        try {
            return mapper.readTree(String.valueOf(texto));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String todaLaAuditoria() {
        StringBuilder sb = new StringBuilder();
        filas(baseDe(e.id()), "SELECT a::text AS fila FROM auditoria a").forEach(f -> sb.append(f.get("fila")));
        return sb.toString();
    }

    @Test
    void conexionYCambioDeCredencialesDelCanalSinValores() {
        JsonNode conectado = exigir(post_(MA + "/canales", e.token(), conexion(ACCESS_TOKEN)), 201);
        String id = conectado.path("id").asText();
        String verificacion = conectado.path("tokenVerificacion").asText();
        String url = conectado.path("urlWebhook").asText();
        String tokenWebhook = url.substring(url.lastIndexOf('/') + 1);

        List<Map<String, Object>> conectados = acciones("MESA_AYUDA.CANAL_CONECTADO");
        assertThat(conectados).hasSize(1);
        Map<String, Object> c = conectados.get(0);
        assertThat(c.get("modulo")).isEqualTo("MESA_AYUDA");
        assertThat(c.get("recurso_tipo")).isEqualTo("CANAL");
        assertThat(c.get("recurso_id")).isEqualTo(id);
        assertThat(c.get("sede_id")).isNull();
        JsonNode cambios = json(c.get("cambios"));
        assertThat(cambios).isNotEmpty();
        for (JsonNode x : cambios) {
            assertThat(x.path("secreto").asBoolean()).isTrue();
            assertThat(x.has("antes")).isFalse();
        }

        exigir(patch_(MA + "/canales/" + id + "/estado", e.token(), Map.of("activo", true)), 200);
        assertThat(acciones("MESA_AYUDA.CANAL_ACTIVADO")).hasSize(1);

        exigir(put_(MA + "/canales/" + id + "/credenciales", e.token(), Map.of("credenciales",
                Map.of("phoneNumberId", PHONE_ID, "wabaId", "556677889900", "accessToken", NUEVO_TOKEN,
                        "appSecret", APP_SECRET))), 200);
        List<Map<String, Object>> cambiadas = acciones("MESA_AYUDA.CREDENCIALES_CAMBIADAS");
        assertThat(cambiadas).hasSize(1);
        JsonNode solo = json(cambiadas.get(0).get("cambios"));
        assertThat(solo).hasSize(1);
        assertThat(solo.get(0).path("campo").asText()).isEqualTo("credenciales.accessToken");
        assertThat(solo.get(0).path("secreto").asBoolean()).isTrue();

        exigir(patch_(MA + "/canales/" + id + "/estado", e.token(), Map.of("activo", false)), 200);
        List<Map<String, Object>> desactivados = acciones("MESA_AYUDA.CANAL_DESACTIVADO");
        assertThat(desactivados).hasSize(1);
        assertThat(desactivados.get(0).get("cambios").toString()).contains("activo");

        String todo = todaLaAuditoria();
        assertThat(todo).doesNotContain(ACCESS_TOKEN).doesNotContain(NUEVO_TOKEN)
                .doesNotContain(APP_SECRET).doesNotContain(verificacion)
                .doesNotContain(tokenWebhook).doesNotContain("••••");
    }
}
