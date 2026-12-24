package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compras.PruebaCompras;

/** Base de las pruebas del cambio precios-y-promociones. */
public abstract class PruebaPrecios extends PruebaCompras {

    protected static final String PRECIOS = "/api/v1/precios";
    protected static final String PROMOCIONES = "/api/v1/promociones";
    protected static final String CUPONES = "/api/v1/cupones";

    protected static final String VENTAS = "/api/v1/ventas";

    protected static Map<String, Object> linea(String producto, Object cantidad, Object... extra) {
        Map<String, Object> l = new HashMap<>(Map.of("productoId", producto, "cantidad", cantidad));
        for (int i = 0; i < extra.length; i += 2) l.put((String) extra[i], extra[i + 1]);
        return l;
    }

    protected static Map<String, Object> venta(List<Map<String, Object>> lineas, String cupon, Object efectivo) {
        Map<String, Object> v = new HashMap<>(Map.of("lineas", lineas));
        if (cupon != null) v.put("cupon", cupon);
        if (efectivo != null) v.put("pagos", List.of(pago("EFECTIVO", efectivo)));
        return v;
    }

    protected static List<JsonNode> elementos(JsonNode arreglo) {
        List<JsonNode> r = new java.util.ArrayList<>();
        arreglo.forEach(r::add);
        return r;
    }

    protected List<JsonNode> modulos() {
        return elementos(exigir(get_("/api/v1/modulos", e.token()), 200));
    }

    protected String categoria(String nombre, String padre) {
        Map<String, Object> c = new HashMap<>(Map.of("nombre", nombre));
        if (padre != null) c.put("padreId", padre);
        return exigir(post_("/api/v1/categorias", e.token(), c), 201).path("id").asText();
    }

    /** Producto con costo, precio, categoría opcional y stock inicial en la tienda al mismo costo. */
    protected String producto(String codigo, Object costo, Object precio, String categoria, Object stock) {
        Map<String, Object> p = new HashMap<>(Map.of("codigo", codigo, "nombre", "Producto " + codigo,
                "unidad", "UND", "costo", costo, "precio", precio));
        if (categoria != null) p.put("categoriaId", categoria);
        String id = exigir(post_("/api/v1/productos", e.token(), p), 201).path("id").asText();
        if (stock != null) {
            ingreso(id, "INVENTARIO_INICIAL", stock, costo);
        }
        return id;
    }

    protected void ingreso(String producto, String motivo, Object cantidad, Object costo) {
        Map<String, Object> linea = new HashMap<>(Map.of("productoId", producto, "cantidad", cantidad));
        if (costo != null) linea.put("costoUnitario", costo);
        exigir(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tienda, "motivo", motivo,
                "lineas", List.of(linea))), 201);
    }

    protected JsonNode precio(String producto) {
        return exigir(get_(PRECIOS + "/productos/" + producto, e.token()), 200);
    }

    /** Promoción con los campos indicados; desde/hasta por defecto: ayer a dentro de 30 días. */
    protected Map<String, Object> promocion(String nombre, String tipo, Map<String, Object> campos) {
        Map<String, Object> p = new HashMap<>(Map.of("nombre", nombre, "tipo", tipo,
                "desde", pe.gestion.compartido.tiempo.Fechas.hoy().minusDays(1).toString(),
                "hasta", pe.gestion.compartido.tiempo.Fechas.hoy().plusDays(30).toString()));
        p.putAll(campos);
        return p;
    }

    protected String crearPromocion(String nombre, String tipo, Map<String, Object> campos) {
        return exigir(post_(PROMOCIONES, e.token(), promocion(nombre, tipo, campos)), 201).path("id").asText();
    }

    protected Map<String, Object> cupon(String codigo, String tipo, Object valor, Map<String, Object> campos) {
        Map<String, Object> c = new HashMap<>(Map.of("codigo", codigo, "tipo", tipo, "valor", valor,
                "desde", pe.gestion.compartido.tiempo.Fechas.hoy().minusDays(1).toString(),
                "hasta", pe.gestion.compartido.tiempo.Fechas.hoy().plusDays(30).toString()));
        c.putAll(campos);
        return c;
    }

    protected String crearCupon(String codigo, String tipo, Object valor, Map<String, Object> campos) {
        return exigir(post_(CUPONES, e.token(), cupon(codigo, tipo, valor, campos)), 201).path("id").asText();
    }

    protected void desactivarPrecios() {
        Respuesta r = patch_("/api/v1/modulos/PRECIOS", e.token(), Map.of("activo", false));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    }
}
