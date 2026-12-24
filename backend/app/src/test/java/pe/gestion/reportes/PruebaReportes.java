package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.simuladores.PruebaSimuladores;

/** Base de las pruebas de reportes: consultas directas a las vistas y armado de diseños. */
public abstract class PruebaReportes extends PruebaSimuladores {

    protected static final String REPORTES = "/api/v1/reportes";

    /** Filas de una vista de la empresa de la prueba. */
    protected List<Map<String, Object>> vista(String consulta) {
        return filas(baseDe(e.id()), consulta);
    }

    /** Un valor decimal de la primera fila. */
    protected BigDecimal valor(String consulta) {
        Object v = vista(consulta).get(0).values().iterator().next();
        return v == null ? null : new BigDecimal(v.toString());
    }

    // ---------- Diseños ----------

    /** Columna con pares clave-valor opcionales: {@code col("ventaNeta", "agregado", "SUMA")}. */
    protected static Map<String, Object> col(String codigo, Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("codigo", codigo);
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    protected static Map<String, Object> filtro(String campo, String operador, Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("campo", campo);
        m.put("operador", operador);
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    protected static Map<String, Object> orden(String columna, String direccion) {
        return Map.of("columna", columna, "direccion", direccion);
    }

    /** Diseño: columnas y, opcionales, "filtros", "agrupar", "orden" y "grafico". */
    protected static Map<String, Object> diseno(List<Map<String, Object>> columnas, Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("columnas", columnas);
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    protected Map<String, Object> reporte(String nombre, String fuente, Map<String, Object> diseno) {
        Map<String, Object> m = new HashMap<>();
        m.put("nombre", nombre);
        m.put("fuente", fuente);
        m.put("definicion", diseno);
        return m;
    }

    protected String guardar(String nombre, String fuente, Map<String, Object> diseno) {
        return exigir(post_(REPORTES, e.token(), reporte(nombre, fuente, diseno)), 201).path("id").asText();
    }

    protected JsonNode ejecutar(String id, Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return exigir(post_(REPORTES + "/" + id + "/ejecucion", e.token(), m), 200);
    }

    protected JsonNode previa(String fuente, Map<String, Object> diseno) {
        return exigir(post_(REPORTES + "/vista-previa", e.token(), Map.of("fuente", fuente, "definicion", diseno)),
                200);
    }

    /** Filas como "NIVEL:v1|v2|…" con los números sin ceros a la derecha. */
    protected static List<String> filasTexto(JsonNode resultado) {
        List<String> r = new ArrayList<>();
        for (JsonNode f : elementos(resultado.path("filas"))) {
            List<String> valores = new ArrayList<>();
            for (JsonNode v : elementos(f.path("valores"))) {
                valores.add(v.isNull() ? "" : v.isNumber()
                        ? v.decimalValue().stripTrailingZeros().toPlainString() : v.asText());
            }
            r.add(f.path("nivel").asText() + ":" + String.join("|", valores));
        }
        return r;
    }

    protected static List<String> textos(JsonNode arreglo) {
        return elementos(arreglo).stream().map(n -> n.isNull() ? "" : n.isNumber()
                ? n.decimalValue().stripTrailingZeros().toPlainString() : n.asText()).toList();
    }

    protected void desactivar(String modulo) {
        Respuesta r = patch_("/api/v1/modulos/" + modulo, e.token(), Map.of("activo", false));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    }

    protected static List<Object> lista(Object... valores) {
        return Arrays.asList(valores);
    }
}
