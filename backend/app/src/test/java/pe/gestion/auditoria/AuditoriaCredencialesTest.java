package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.pagos.PruebaPagos;

/**
 * Cambio auditoria-y-observabilidad, tarea 3.6: conexión, cambio de credenciales, activación, desactivación y
 * eliminación de cuentas de pasarela. Las credenciales solo figuran como cambiadas, nunca con sus valores.
 */
class AuditoriaCredencialesTest extends PruebaPagos {

    private static final String NUEVA = "sk_test_nueva5678";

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

    /** Toda la auditoría de la empresa como texto, fila por fila. */
    private String todaLaAuditoria() {
        StringBuilder sb = new StringBuilder();
        filas(baseDe(e.id()), "SELECT a::text AS fila FROM auditoria a").forEach(f -> sb.append(f.get("fila")));
        return sb.toString();
    }

    private static void sinSecretos(Object texto) {
        assertThat(String.valueOf(texto)).doesNotContain(CLAVE_SECRETA).doesNotContain("abcd1234")
                .doesNotContain(NUEVA).doesNotContain("nueva5678").doesNotContain("sk_test_")
                .doesNotContain(CLAVE_PUBLICA).doesNotContain("••••");
    }

    @Test
    void cambioDeCredencialesDeUnaPasarelaNoGuardaLaClave() {
        JsonNode cuenta = exigir(post_(CUENTAS, e.token(), conexion(CLAVE_SECRETA)), 201);
        String id = cuenta.path("id").asText();

        List<Map<String, Object>> conectadas = acciones("PAGOS.CUENTA_CONECTADA");
        assertThat(conectadas).hasSize(1);
        Map<String, Object> c = conectadas.get(0);
        assertThat(c.get("modulo")).isEqualTo("PAGOS_EN_LINEA");
        assertThat(c.get("recurso_tipo")).isEqualTo("CUENTA_PASARELA");
        assertThat(c.get("recurso_id")).isEqualTo(id);
        assertThat(c.get("sede_id")).isNull();
        assertThat(json(c.get("detalle")).path("pasarela").asText()).isEqualTo("SIMULADA");
        for (JsonNode x : json(c.get("cambios"))) {
            assertThat(x.path("secreto").asBoolean()).isTrue();
            assertThat(x.has("antes")).isFalse();
            assertThat(x.has("despues")).isFalse();
        }
        sinSecretos(c.get("fila"));

        exigir(patch_(CUENTAS + "/" + id + "/estado", e.token(), Map.of("activa", true)), 200);
        List<Map<String, Object>> activadas = acciones("PAGOS.CUENTA_ACTIVADA");
        assertThat(activadas).hasSize(1);
        JsonNode activa = json(activadas.get(0).get("cambios")).get(0);
        assertThat(activa.path("campo").asText()).isEqualTo("activa");
        assertThat(activa.path("antes").asBoolean()).isFalse();
        assertThat(activa.path("despues").asBoolean()).isTrue();

        // Reemplaza solo la clave secreta: el registro dice que cambió, sin la anterior ni la nueva.
        exigir(put_(CUENTAS + "/" + id + "/credenciales", e.token(), Map.of("credenciales",
                Map.of("clavePublica", CLAVE_PUBLICA, "claveSecreta", NUEVA))), 200);
        List<Map<String, Object>> cambiadas = acciones("PAGOS.CREDENCIALES_CAMBIADAS");
        assertThat(cambiadas).hasSize(1);
        Map<String, Object> r = cambiadas.get(0);
        JsonNode cambios = json(r.get("cambios"));
        assertThat(cambios).hasSize(1);
        assertThat(cambios.get(0).path("campo").asText()).isEqualTo("credenciales.claveSecreta");
        assertThat(cambios.get(0).path("secreto").asBoolean()).isTrue();
        assertThat(cambios.get(0).has("antes")).isFalse();
        assertThat(cambios.get(0).has("despues")).isFalse();
        sinSecretos(r.get("cambios"));
        sinSecretos(r.get("detalle"));
        sinSecretos(r.get("fila"));

        // Desconexión: desactivar y eliminar.
        exigir(patch_(CUENTAS + "/" + id + "/estado", e.token(), Map.of("activa", false)), 200);
        assertThat(acciones("PAGOS.CUENTA_DESACTIVADA")).hasSize(1);
        assertThat(delete_(CUENTAS + "/" + id, e.token()).estado()).isEqualTo(204);
        List<Map<String, Object>> eliminadas = acciones("PAGOS.CUENTA_ELIMINADA");
        assertThat(eliminadas).hasSize(1);
        assertThat(eliminadas.get(0).get("cambios").toString()).contains("\"secreto\": true");

        // Ningún registro de la empresa tiene una parte de las claves.
        sinSecretos(todaLaAuditoria());
    }

    @Test
    void credencialesRechazadasNoDejanAccion() {
        String id = exigir(post_(CUENTAS, e.token(), conexion(CLAVE_SECRETA)), 201).path("id").asText();
        Respuesta mala = put_(CUENTAS + "/" + id + "/credenciales", e.token(), Map.of("credenciales",
                Map.of("clavePublica", CLAVE_PUBLICA, "claveSecreta", "sk_live_zzzz9999")));
        assertThat(mala.estado()).isEqualTo(422);
        assertThat(acciones("PAGOS.CREDENCIALES_CAMBIADAS")).isEmpty();
        assertThat(todaLaAuditoria()).doesNotContain("zzzz9999");
    }
}
