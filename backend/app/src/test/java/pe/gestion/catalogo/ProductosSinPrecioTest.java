package pe.gestion.catalogo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.precios.PruebaPrecios;

/** Cambio crear-productos-sin-precio: el producto sin precio se guarda, se completa después y no se vende hasta entonces. */
class ProductosSinPrecioTest extends PruebaPrecios {

    private static final String PRODUCTOS = "/api/v1/productos";
    private static final String MODELOS = "/api/v1/modelos-producto";
    private static final String PERMISO = "INVENTARIO:PRECIOS";

    @Autowired
    MigradorEmpresas migrador;

    private static Map<String, Object> ficha(String codigo, Object... extra) {
        Map<String, Object> m = mapa(extra);
        m.put("codigo", codigo);
        m.put("nombre", "Producto " + codigo);
        m.put("unidad", "UND");
        return m;
    }

    private String crear(String token, String codigo, Object... extra) {
        return exigir(post_(PRODUCTOS, token, ficha(codigo, extra)), 201).path("id").asText();
    }

    private JsonNode producto(String id) {
        return exigir(get_(PRODUCTOS + "/" + id, e.token()), 200);
    }

    private String almacenero(String nombre) {
        return usuario(nombre, Set.of("INVENTARIO:VER", "INVENTARIO:EDITAR", "INVENTARIO:INGRESAR"));
    }

    private List<JsonNode> pendientes(String token) {
        return elementos(exigir(get_(PRODUCTOS + "?sinPrecio=true", token), 200).path("contenido"));
    }

    private static void sinPrecio(JsonNode p) {
        assertThat(p.path("sinPrecio").asBoolean()).as(p.toString()).isTrue();
        for (String campo : List.of("precio", "margen", "margenPorcentaje", "advertencias")) {
            assertThat(p.has(campo)).as(campo + " en " + p).isFalse();
        }
    }

    private static void conPrecio(JsonNode p, String precio) {
        assertThat(p.path("sinPrecio").asBoolean(true)).as(p.toString()).isFalse();
        assertThat(d(p.path("precio"))).isEqualByComparingTo(precio);
    }

    private static void rechazada(Respuesta r, String producto) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("PRODUCTO_SIN_PRECIO");
        assertThat(r.texto("productoId")).isEqualTo(producto);
    }

    // ---------- Producto ----------

    @Test
    void elAlmaceneroLoCreaEIngresaYQuienAdministraLoCompleta() {
        String luis = almacenero("Luis");
        String gorra = crear(luis, "GORRA-01");
        exigir(post_("/api/v1/inventario/ingresos", luis, Map.of("almacenId", tienda, "motivo", "INVENTARIO_INICIAL",
                "lineas", List.of(linea(gorra, 10)))), 201);
        JsonNode p = producto(gorra);
        sinPrecio(p);
        assertThat(p.path("activo").asBoolean()).isTrue();
        assertThat(d(p.path("costo"))).isEqualByComparingTo("0");
        assertThat(d(stock(gorra).path("total"))).isEqualByComparingTo("10");
        // También se cuenta
        exigir(post_("/api/v1/inventario/ajustes", e.token(), Map.of("almacenId", tienda, "motivo", "CONTEO",
                "conteos", List.of(Map.of("productoId", gorra, "cantidadContada", 9)))), 201);

        conPrecio(exigir(put_(PRODUCTOS + "/" + gorra, e.token(), ficha("GORRA-01", "costo", 12, "precio", 25)), 200),
                "25");
        assertThat(pendientes(e.token())).isEmpty();
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(gorra, 1)), null, 25)), 201);

        // El historial no inventa un precio anterior
        List<JsonNode> historial = elementos(exigir(get_(PRECIOS + "/productos/" + gorra + "/historial", e.token()), 200));
        assertThat(historial).hasSize(1);
        assertThat(historial.get(0).has("anterior")).as(historial.toString()).isFalse();
        assertThat(d(historial.get(0).path("nuevo"))).isEqualByComparingTo("25");
    }

    @Test
    void precioCeroEsUnPrecioYNuncaSeVuelveAQuedarSinEl() {
        String bolsa = crear(e.token(), "BOLSA", "precio", 0);
        conPrecio(producto(bolsa), "0");
        assertThat(pendientes(e.token())).isEmpty();
        String polo = producto("POLO", 20, 50, null, 10);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1), linea(ingresada(bolsa), 1)), null, 50)), 201);

        // Fijar 0 a uno que no tenía precio lo completa, desde la ficha y desde Precios
        String a = crear(e.token(), "A");
        conPrecio(exigir(put_(PRODUCTOS + "/" + a, e.token(), ficha("A", "precio", 0)), 200), "0");
        String b = crear(e.token(), "B");
        conPrecio(exigir(put_(PRECIOS + "/productos/" + b, e.token(), Map.of("precio", 0)), 200), "0");
        conPrecio(producto(b), "0");

        // Lo que no se envía no cambia, así que no hay forma de quitarle el precio
        String c = crear(e.token(), "C", "costo", 18, "precio", 25);
        JsonNode editado = exigir(put_(PRODUCTOS + "/" + c, e.token(), ficha("C", "descripcion", "Otra")), 200);
        conPrecio(editado, "25");
        assertThat(d(editado.path("costo"))).isEqualByComparingTo("18");
        assertThat(editado.path("descripcion").asText()).isEqualTo("Otra");
    }

    @Test
    void editarLaFichaNoPisaElPrecioPuestoALaVez() throws Exception {
        String luis = almacenero("Luis");
        String gorra = crear(e.token(), "GORRA-01");
        // Luis ya leyó la ficha sin precio cuando otra persona se lo pone
        Respuesta r = aLaVez(fila("producto", gorra),
                List.of("UPDATE producto SET precio = 25, costo = 12, sin_precio = false WHERE id = '" + gorra + "'"),
                () -> put_(PRODUCTOS + "/" + gorra, luis, ficha("GORRA-01", "descripcion", "Azul"))).get(0);
        exigir(r, 200);
        JsonNode p = producto(gorra);
        conPrecio(p, "25");
        assertThat(d(p.path("costo"))).isEqualByComparingTo("12");
        assertThat(p.path("descripcion").asText()).isEqualTo("Azul");
    }

    private String ingresada(String producto) {
        ingreso(producto, "INVENTARIO_INICIAL", 10, null);
        return producto;
    }

    // ---------- Permiso ----------

    @Test
    void sinElPermisoNoSePonenCostoNiPrecio() {
        String luis = almacenero("Luis");
        for (String campo : List.of("costo", "precio")) {
            negada(post_(PRODUCTOS, luis, ficha("X-" + campo, campo, 25)));
            negada(post_(MODELOS, luis, modelo("M-" + campo, campo, 25)));
        }
        assertThat(filas(baseDe(e.id()), "SELECT id FROM producto UNION SELECT id FROM modelo")).isEmpty();

        String p = crear(e.token(), "GORRA-01", "costo", 18, "precio", 25);
        // Tampoco con el mismo valor: así no se averigua un costo
        negada(put_(PRODUCTOS + "/" + p, luis, ficha("GORRA-01", "descripcion", "No", "costo", 18)));
        negada(put_(PRODUCTOS + "/" + p, luis, ficha("GORRA-01", "descripcion", "No", "precio", 25)));
        assertThat(producto(p).has("descripcion")).isFalse();
        JsonNode editado = exigir(put_(PRODUCTOS + "/" + p, luis,
                ficha("GORRA-01", "descripcion", "Azul", "stockMinimo", 5)), 200);
        conPrecio(editado, "25");
        assertThat(d(editado.path("stockMinimo"))).isEqualByComparingTo("5");

        String m = exigir(post_(MODELOS, e.token(), modelo("POLO", "costo", 22, "precio", 40)), 201).path("id").asText();
        String s = generar(luis, m, "S").get(0).path("id").asText();
        negada(put_(MODELOS + "/" + m, luis, modelo("POLO", "precio", 40)));
        negada(put_(MODELOS + "/" + m, luis, modelo("POLO", "costo", 22)));
        assertThat(put_(MODELOS + "/" + m + "/variantes/" + s + "/precio-propio", luis, Map.of("precio", 45)).estado())
                .isEqualTo(403);
        assertThat(delete_(MODELOS + "/" + m + "/variantes/" + s + "/precio-propio", luis).estado()).isEqualTo(403);
        JsonNode mod = exigir(put_(MODELOS + "/" + m, luis, modelo("POLO", "descripcion", "Algodón")), 200);
        conPrecio(mod, "40");
        assertThat(mod.has("costo")).as("quien no pone precios no ve el costo").isFalse();
        assertThat(d(exigir(get_(MODELOS + "/" + m, e.token()), 200).path("costo"))).isEqualByComparingTo("22");
        conPrecio(producto(s), "40");
        assertThat(producto(s).path("precioPropio").asBoolean()).isFalse();
    }

    private static void negada(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("ACCESO_DENEGADO");
    }

    @Test
    void elAdministradorRecibeElPermisoYLosDemasRolesNo() {
        assertThat(permisos(e.token())).contains(PERMISO);
        almacenero("Luis");
        String base = baseDe(e.id());
        sql(base, "DELETE FROM rol_permiso WHERE permiso = '" + PERMISO + "'");
        migrador.migrar(e.id(), base);
        assertThat(permisos(tokenEmpresa(e.adminCorreo(), CLAVE, e.id()))).contains(PERMISO);
        assertThat(filas(base, "SELECT rol_id FROM rol_permiso WHERE permiso = '" + PERMISO + "'")).hasSize(1);
    }

    private String permisos(String token) {
        return get_("/api/v1/auth/sesiones/actual", token).cuerpo().path("permisos").toString();
    }

    // ---------- Pendientes ----------

    @Test
    void laListaDiceQuienLosCreoYCuando() {
        String luis = almacenero("Luis");
        crear(luis, "GORRA-01");
        crear(luis, "GORRA-02");
        crear(e.token(), "CON-PRECIO", "precio", 5);
        List<JsonNode> lista = pendientes(e.token());
        assertThat(lista).extracting(x -> x.path("codigo").asText()).containsExactly("GORRA-01", "GORRA-02");
        for (JsonNode p : lista) {
            assertThat(p.path("creadoPor").path("nombre").asText()).as(p.toString()).isEqualTo("Luis");
            assertThat(p.path("creadoEn").asText()).isNotBlank();
        }
        assertThat(elementos(exigir(get_(PRODUCTOS + "?sinPrecio=false", e.token()), 200).path("contenido")))
                .extracting(x -> x.path("codigo").asText()).containsExactly("CON-PRECIO");
        assertThat(elementos(exigir(get_(PRODUCTOS + "?sinPrecio=true&q=02", luis), 200).path("contenido"))).hasSize(1);

        // Si quien lo creó ya no está activo, llega sin nombre
        sql(CONTROL, "UPDATE auth.membresia SET activo = false WHERE usuario_id = '"
                + lista.get(0).path("creadoPor").path("id").asText() + "'");
        assertThat(pendientes(e.token()).get(0).path("creadoPor").has("nombre")).isFalse();
        assertThat(pendientes(e.token()).get(0).path("creadoPor").path("id").asText()).isNotBlank();
        assertThat(get_(PRODUCTOS + "?sinPrecio=true", usuario("Ana", Set.of("VENTAS:VER"))).estado()).isEqualTo(403);
    }

    // ---------- Modelos ----------

    private static Map<String, Object> modelo(String codigo, Object... extra) {
        Map<String, Object> m = ficha(codigo, extra);
        m.put("atributos", List.of("TALLA"));
        return m;
    }

    private List<JsonNode> generar(String token, String modelo, String... tallas) {
        return elementos(exigir(post_(MODELOS + "/" + modelo + "/variantes/generacion", token,
                Map.of("valores", Map.of("TALLA", List.of(tallas)))), 200).path("creadas"));
    }

    private List<JsonNode> variantes(String modelo) {
        return elementos(exigir(get_(MODELOS + "/" + modelo, e.token()), 200).path("variantes"));
    }

    @Test
    void elPrecioYElCostoDelModeloLlegaALasVariantesQueLosEsperan() {
        JsonNode m = exigir(post_(MODELOS, e.token(), modelo("POLO")), 201);
        assertThat(m.path("sinPrecio").asBoolean()).isTrue();
        assertThat(m.has("precio")).isFalse();
        String id = m.path("id").asText();
        List<JsonNode> creadas = generar(e.token(), id, "XS", "S", "M", "L", "XL", "XXL");
        creadas.forEach(ProductosSinPrecioTest::sinPrecio);
        String s = creadas.stream().filter(x -> x.path("codigo").asText().equals("POLO-S")).findFirst().orElseThrow()
                .path("id").asText();
        ingreso(s, "COMPRA", 5, 24);
        // Editar el modelo sin precio no completa sus variantes
        exigir(put_(MODELOS + "/" + id, e.token(), modelo("POLO", "descripcion", "Algodón")), 200);
        variantes(id).forEach(ProductosSinPrecioTest::sinPrecio);

        exigir(put_(MODELOS + "/" + id, e.token(), modelo("POLO", "costo", 22, "precio", 40)), 200);
        for (JsonNode v : variantes(id)) {
            conPrecio(v, "40");
            assertThat(v.path("precioPropio").asBoolean()).isFalse();
            assertThat(d(v.path("costo"))).isEqualByComparingTo(v.path("id").asText().equals(s) ? "24" : "22");
        }
    }

    @Test
    void unaVarianteTienePrecioPropioAunqueElModeloNo() {
        String id = exigir(post_(MODELOS, e.token(), modelo("POLO")), 201).path("id").asText();
        List<JsonNode> creadas = generar(e.token(), id, "S", "XXL");
        String xxl = creadas.get(1).path("id").asText();
        String s = creadas.get(0).path("id").asText();
        assertThat(creadas.get(1).path("codigo").asText()).isEqualTo("POLO-XXL");
        String ruta = MODELOS + "/" + id + "/variantes/" + xxl + "/precio-propio";

        Respuesta sinPropio = delete_(ruta, e.token());
        assertThat(sinPropio.codigo()).as("sin precio propio que quitar").isEqualTo("MODELO_SIN_PRECIO");
        conPrecio(exigir(put_(ruta, e.token(), Map.of("precio", 45)), 200), "45");
        Respuesta quitar = delete_(ruta, e.token());
        assertThat(quitar.estado()).isEqualTo(422);
        assertThat(quitar.codigo()).isEqualTo("MODELO_SIN_PRECIO");
        conPrecio(producto(xxl), "45");

        ingresada(xxl);
        ingresada(s);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(xxl, 1)), null, 45)), 201);
        rechazada(post_(VENTAS, e.token(), venta(List.of(linea(s, 1)), null, 45)), s);

        // Precio 0 en la variante también es propio mientras el modelo no tenga precio
        exigir(put_(PRODUCTOS + "/" + s, e.token(), ficha("POLO-S", "precio", 0)), 200);
        assertThat(producto(s).path("precioPropio").asBoolean()).isTrue();
        exigir(put_(MODELOS + "/" + id, e.token(), modelo("POLO", "precio", 40)), 200);
        conPrecio(producto(xxl), "45");
        conPrecio(producto(s), "0");
        conPrecio(exigir(delete_(ruta, e.token()), 200), "40");
    }

    // ---------- Ventas ----------

    @Test
    void noSeVendeNiConElPrecioEscrito() {
        String gorra = ingresada(crear(e.token(), "GORRA-01"));
        String polo = producto("POLO", 20, 50, null, 10);
        String cajera = usuario("Cajera", Set.of("VENTAS:CREAR", "VENTAS:VER"));
        Map<String, Object> escrito = linea(gorra, 1, "precioUnitario", 25);

        for (String token : List.of(e.token(), cajera)) {
            rechazada(post_(VENTAS, token, venta(List.of(linea(polo, 1), linea(gorra, 1)), null, 50)), gorra);
            rechazada(post_(VENTAS, token, venta(List.of(escrito), null, 25)), gorra);
            rechazada(post_(VENTAS + "/calculo", token, new HashMap<>(Map.of("lineas", List.of(escrito)))), gorra);
            rechazada(post_(VENTAS + "/calculo", token, new HashMap<>(Map.of("lineas", List.of(linea(gorra, 1))))),
                    gorra);
        }
        assertThat(filas(baseDe(e.id()), "SELECT id FROM venta UNION SELECT id FROM venta_pago")).isEmpty();
        assertThat(d(stock(gorra).path("total"))).isEqualByComparingTo("10");
        assertThat(d(stock(polo).path("total"))).isEqualByComparingTo("10");
    }

    @Test
    void conPrecioSoloEnUnaSedeSeVendeAhi() {
        String central = sedeCentral();
        String norte = sedeNorte();
        String gorra = ingresada(crear(e.token(), "GORRA-01"));
        surtir(gorra, norte, 5, 12);
        JsonNode sedes = exigir(put_(PRODUCTOS + "/" + gorra + "/precios-sede/" + norte, e.token(),
                Map.of("precio", 28)), 200);
        assertThat(sedes.get(0).has("precioBase")).as(sedes.toString()).isFalse();
        sinPrecio(producto(gorra));

        Map<String, Object> v = venta(List.of(linea(gorra, 1)), null, 28);
        v.put("sedeId", norte);
        assertThat(d(exigir(post_(VENTAS, e.token(), v), 201).path("total"))).isEqualByComparingTo("28");
        v.put("sedeId", central);
        rechazada(post_(VENTAS, e.token(), v), gorra);

        exigir(delete_(PRODUCTOS + "/" + gorra + "/precios-sede/" + norte, e.token()), 200);
        v.put("sedeId", norte);
        rechazada(post_(VENTAS, e.token(), v), gorra);
    }
}
