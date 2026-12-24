package pe.gestion.compras;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.caja.PruebaCaja;

/** Utilidades comunes para las pruebas de compras: empresa de ropa, lista de faltantes, compras y recepciones. */
public abstract class PruebaCompras extends PruebaCaja {

    protected String sede;

    @Override
    @BeforeEach
    protected void prepararEmpresa() {
        e = nuevaEmpresa("ROPA");
        tienda = get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
        sede = get_("/api/v1/sedes", e.token()).cuerpo().get(0).path("id").asText();
    }

    protected static Map<String, Object> mapa(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            if (kv[i + 1] != null) m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    protected static <T> T ok(Respuesta r, int estado) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(estado);
        return null;
    }

    protected JsonNode exigir(Respuesta r, int estado) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(estado);
        return r.cuerpo();
    }

    // ---------- Proveedores ----------

    protected String proveedor(String nombre, Object... extra) {
        Map<String, Object> m = mapa(extra);
        m.put("nombre", nombre);
        return exigir(post_("/api/v1/proveedores", e.token(), m), 201).path("id").asText();
    }

    // ---------- Lista y pedidos ----------

    protected JsonNode anotar(String token, Object... kv) {
        return exigir(post_("/api/v1/compras/listas/" + sede + "/lineas", token, mapa(kv)), 201);
    }

    protected JsonNode lista() {
        return exigir(get_("/api/v1/compras/listas/" + sede, e.token()), 200);
    }

    protected JsonNode enviar(String token, Object... kv) {
        return exigir(post_("/api/v1/compras/listas/" + sede + "/envio", token, mapa(kv)), 200);
    }

    protected JsonNode pedido(String id) {
        return exigir(get_("/api/v1/compras/pedidos/" + id, e.token()), 200);
    }

    protected Respuesta marcar(String linea, Object... kv) {
        return post_("/api/v1/compras/pedidos/lineas/" + linea + "/marca", e.token(), mapa(kv));
    }

    protected JsonNode linea(JsonNode pedido, String descripcion) {
        for (JsonNode l : pedido.path("lineas")) {
            if (l.path("descripcion").asText().equals(descripcion)) return l;
        }
        throw new AssertionError("Línea no encontrada: " + descripcion + " en " + pedido);
    }

    protected List<JsonNode> lineasActivas(JsonNode pedido) {
        List<JsonNode> r = new ArrayList<>();
        for (JsonNode l : pedido.path("lineas")) {
            if (!"DESISTIDO".equals(l.path("estado").asText())) r.add(l);
        }
        return r;
    }

    // ---------- Compras ----------

    protected static Map<String, Object> lineaCompra(String descripcion, Object cantidad, Object costo, Object... extra) {
        Map<String, Object> m = mapa(extra);
        m.put("descripcion", descripcion);
        m.put("cantidad", cantidad);
        m.put("costoUnitario", costo);
        return m;
    }

    protected static Map<String, Object> pagoCompra(String origen, Object monto, Object... extra) {
        Map<String, Object> m = mapa(extra);
        m.put("origen", origen);
        m.put("monto", monto);
        return m;
    }

    protected Respuesta comprar(Map<String, Object> datos) {
        return post_("/api/v1/compras", e.token(), datos);
    }

    protected JsonNode comprarOk(Map<String, Object> datos) {
        return exigir(comprar(datos), 201);
    }

    // ---------- Recepciones ----------

    protected JsonNode recibir(Map<String, Object> datos) {
        return exigir(post_("/api/v1/compras/recepciones", e.token(), datos), 201);
    }

    protected JsonNode recepcion(String id, String token) {
        return exigir(get_("/api/v1/compras/recepciones/" + id, token), 200);
    }

    protected JsonNode lineaRecepcion(JsonNode r, String descripcion) {
        for (JsonNode l : r.path("lineas")) {
            if (l.path("descripcion").asText().equals(descripcion)) return l;
        }
        throw new AssertionError("Línea no encontrada: " + descripcion + " en " + r);
    }

    protected JsonNode stock(String producto) {
        return get_("/api/v1/inventario/productos/" + producto + "/stock", e.token()).cuerpo();
    }
}
