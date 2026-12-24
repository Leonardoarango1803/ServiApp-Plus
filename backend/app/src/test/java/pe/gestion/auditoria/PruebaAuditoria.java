package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.precios.PruebaPrecios;

/**
 * Base de las pruebas de acciones detalladas (cambio auditoria-y-observabilidad, grupo 3): lee la tabla
 * {@code auditoria} de la empresa de la prueba.
 */
abstract class PruebaAuditoria extends PruebaPrecios {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Registros de acción con ese código, del más antiguo al más reciente; cambios y detalle como JSON. */
    protected List<Map<String, Object>> acciones(String codigo) {
        return filas(baseDe(e.id()), "SELECT actor, tipo, modulo, accion, recurso_tipo, recurso_id, sede_id, "
                + "usuario_id, metodo, ruta, estado_http, ip, cambios::text AS cambios, detalle::text AS detalle "
                + "FROM auditoria WHERE accion = '" + codigo + "' ORDER BY fecha, id");
    }

    /** El único registro de acción con ese código. */
    protected Map<String, Object> accion(String codigo) {
        List<Map<String, Object>> r = acciones(codigo);
        assertThat(r).as("registros " + codigo).hasSize(1);
        return r.get(0);
    }

    /** El último registro de acción con ese código. */
    protected Map<String, Object> ultima(String codigo) {
        List<Map<String, Object>> r = acciones(codigo);
        assertThat(r).as("registros " + codigo).isNotEmpty();
        return r.get(r.size() - 1);
    }

    /** Registros automáticos ({@code SOLICITUD}) de una ruta. */
    protected List<Map<String, Object>> solicitudes(String ruta) {
        return filas(baseDe(e.id()), "SELECT * FROM auditoria WHERE tipo = 'SOLICITUD' AND ruta = '" + ruta + "'");
    }

    protected static JsonNode json(Object texto) {
        try {
            return JSON.readTree(texto == null ? "null" : texto.toString());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** El cambio de un campo en el registro, o un nodo ausente si el campo no cambió. */
    protected static JsonNode cambio(Map<String, Object> registro, String campo) {
        for (JsonNode c : json(registro.get("cambios"))) {
            if (campo.equals(c.path("campo").asText())) return c;
        }
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    protected static JsonNode detalle(Map<String, Object> registro) {
        return json(registro.get("detalle"));
    }

    /** Valores de un nodo arreglo como textos. */
    protected static List<String> textos(JsonNode arreglo) {
        List<String> r = new java.util.ArrayList<>();
        arreglo.forEach(n -> r.add(n.asText()));
        return r;
    }

    /** Sube la empresa al plan PRO, que admite más sedes. */
    protected void planPro() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
    }

    protected String nuevaSede(String codigo, String nombre) {
        return exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", nombre)), 201)
                .path("id").asText();
    }
}
