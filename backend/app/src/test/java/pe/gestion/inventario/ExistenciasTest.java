package pe.gestion.inventario;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.tiendaweb.PruebaTiendaWeb;

/**
 * Cambio listar-productos-con-stock: la lista de productos y modelos con su stock en la tienda y en la sede, para quien
 * tiene INVENTARIO:VER.
 */
class ExistenciasTest extends PruebaTiendaWeb {

    private static final String EXISTENCIAS = "/api/v1/inventario/existencias";
    private static final String MODELOS = "/api/v1/modelos-producto";

    private JsonNode listar(String token, String filtros) {
        JsonNode r = exigir(get_(EXISTENCIAS + filtros, token), 200);
        assertThat(r.toString().toLowerCase()).as(r.toString()).doesNotContain("costo").doesNotContain("margen");
        return r;
    }

    private JsonNode listar(String filtros) {
        return listar(e.token(), filtros);
    }

    private JsonNode unica(String token, String filtros) {
        JsonNode r = listar(token, filtros);
        assertThat(r.path("contenido")).as(r.toString()).hasSize(1);
        assertThat(r.path("total").asInt()).isEqualTo(1);
        return r.path("contenido").get(0);
    }

    private JsonNode unica(String filtros) {
        return unica(e.token(), filtros);
    }

    private static List<String> codigos(JsonNode r) {
        return elementos(r.path("contenido")).stream().map(t -> t.path("codigo").asText()).toList();
    }

    /** Usuario con solo los permisos dados, asignado a una sede. */
    private String deSede(String nombre, String sede, Set<String> permisos) {
        String rol = exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol " + nombre, "permisos", permisos)),
                201).path("id").asText();
        String correo = nombre.toLowerCase() + e.ruc() + "@empresa.test";
        String id = exigir(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre,
                "claveTemporal", CLAVE, "roles", Set.of(rol))), 201).path("id").asText();
        exigir(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(sede),
                "sedePorDefectoId", sede)), 200);
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    private String productoCon(String codigo, Object... extra) {
        Map<String, Object> p = new HashMap<>(Map.of("codigo", codigo, "nombre", "Producto " + codigo, "unidad", "UND",
                "costo", 4));
        p.putAll(mapa(extra));
        return exigir(post_("/api/v1/productos", e.token(), p), 201).path("id").asText();
    }

    private String modelo(String codigo, String nombre, Object precio, List<String> tallas) {
        Map<String, Object> m = new HashMap<>(Map.of("codigo", codigo, "nombre", nombre, "unidad", "UND", "costo", 22,
                "atributos", List.of("TALLA")));
        if (precio != null) m.put("precio", precio);
        String id = exigir(post_(MODELOS, e.token(), m), 201).path("id").asText();
        exigir(post_(MODELOS + "/" + id + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", tallas))), 200);
        return id;
    }

    private String variante(String modelo, String talla) {
        return elementos(exigir(get_("/api/v1/productos?modeloId=" + modelo, e.token()), 200).path("contenido"))
                .stream().filter(p -> p.path("codigo").asText().endsWith("-" + talla)).findFirst().orElseThrow()
                .path("id").asText();
    }

    private void stockDirecto(String producto, String almacen, Object cantidad) {
        sql(baseDe(e.id()), "INSERT INTO stock (id, producto_id, almacen_id, cantidad) VALUES (gen_random_uuid(), '"
                + producto + "', '" + almacen + "', " + cantidad + ")");
    }

    private void ingresar(String producto, String almacen, String ubicacion, Object cantidad) {
        Map<String, Object> linea = new HashMap<>(Map.of("productoId", producto, "cantidad", cantidad,
                "costoUnitario", 4));
        if (ubicacion != null) linea.put("ubicacionId", ubicacion);
        exigir(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", almacen, "motivo", "COMPRA",
                "lineas", List.of(linea))), 201);
    }

    // ---------- Escenarios ----------

    @Test
    void productoConStockEnLaTiendaYEnElAlmacen() throws Exception {
        String norte = sedeNorte();
        String tiendaNorte = elementos(exigir(get_("/api/v1/almacenes?sedeId=" + norte, e.token()), 200)).get(0)
                .path("id").asText();
        String deposito = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "DEP-N", "nombre",
                "Depósito Norte", "tipo", "SECUNDARIO", "sedeId", norte)), 201).path("id").asText();
        String polo = productoCon("POLO-01", "precio", 30);
        ingresar(polo, tiendaNorte, null, 5);
        ingresar(polo, deposito, null, 20);
        ingresar(polo, tienda, null, 7);
        exigir(put_("/api/v1/productos/" + polo + "/precios-sede/" + norte, e.token(), Map.of("precio", 35)), 200);
        String foto = exigir(subirFoto(polo, png(300, 300), e.token()), 201).path("id").asText();
        String almacenero = deSede("Alma", norte, Set.of("INVENTARIO:VER"));

        JsonNode r = listar(almacenero, "");
        assertThat(r.path("sedeId").asText()).isEqualTo(norte);
        assertThat(r.path("almacenTiendaId").asText()).isEqualTo(tiendaNorte);
        assertThat(r.path("exacto").asBoolean()).isFalse();
        assertThat(r.path("pagina").asInt()).isZero();
        JsonNode t = r.path("contenido").get(0);
        assertThat(t.path("id").asText()).isEqualTo(polo);
        assertThat(t.path("tipo").asText()).isEqualTo("PRODUCTO");
        assertThat(t.path("codigo").asText()).isEqualTo("POLO-01");
        assertThat(t.path("unidad").asText()).isEqualTo("UND");
        assertThat(t.path("activo").asBoolean()).isTrue();
        assertThat(d(t.path("stockTienda"))).isEqualByComparingTo("5");
        assertThat(d(t.path("stockSede"))).isEqualByComparingTo("25");
        assertThat(d(t.path("precio"))).isEqualByComparingTo("35");
        assertThat(t.path("sinPrecio").asBoolean()).isFalse();
        assertThat(t.path("fotoId").asText()).isEqualTo(foto);
        assertThat(t.path("fotoProductoId").asText()).isEqualTo(polo);
        assertThat(t.path("porReponer").asBoolean()).isFalse();
        for (String campo : List.of("modeloId", "variantes", "creadoPor", "creadoEn")) {
            assertThat(t.has(campo)).as(campo).isFalse();
        }
        assertThat(listar(almacenero, "?sedeId=" + norte).path("contenido").get(0)).isEqualTo(t);

        // Lo que está en un estante de la tienda no se vende sin sacarlo, pero sigue en la sede
        String estante = exigir(post_("/api/v1/almacenes/" + tiendaNorte + "/ubicaciones", e.token(),
                Map.of("codigo", "A", "nombre", "Góndola A")), 201).path("id").asText();
        ingresar(polo, tiendaNorte, estante, 2);
        JsonNode conEstante = unica(almacenero, "?q=POLO");
        assertThat(d(conEstante.path("stockTienda"))).isEqualByComparingTo("5");
        assertThat(d(conEstante.path("stockSede"))).isEqualByComparingTo("27");

        JsonNode central = unica("?q=POLO&sedeId=" + sedeCentral());
        assertThat(d(central.path("stockTienda"))).isEqualByComparingTo("7");
        assertThat(d(central.path("precio"))).isEqualByComparingTo("30");

        Respuesta sinPermiso = get_(EXISTENCIAS, usuario("Vera", Set.of("VENTAS:CREAR", "VENTAS:VER")));
        assertThat(sinPermiso.estado()).isEqualTo(403);
        assertThat(sinPermiso.codigo()).isEqualTo("PERMISO_DENEGADO");
    }

    @Test
    void unModeloSumaSusVariantesSinRestarLasNegativas() throws Exception {
        String m = modelo("CAM-BAS", "Camiseta básica", 39, List.of("S", "M", "L"));
        String s = variante(m, "S");
        String mediana = variante(m, "M");
        ingresar(s, tienda, null, 3);
        ingresar(mediana, tienda, null, 2);
        stockDirecto(variante(m, "L"), tienda, -1);
        exigir(put_("/api/v1/productos/" + mediana + "/precios-sede/" + sedeCentral(), e.token(),
                Map.of("precio", 35)), 200);
        String foto = exigir(subirFoto(mediana, png(300, 300), e.token()), 201).path("id").asText();

        JsonNode t = unica("");
        assertThat(t.path("tipo").asText()).isEqualTo("MODELO");
        assertThat(t.path("id").asText()).isEqualTo(m);
        assertThat(t.path("codigo").asText()).isEqualTo("CAM-BAS");
        assertThat(t.path("nombre").asText()).isEqualTo("Camiseta básica");
        assertThat(t.path("activo").asBoolean()).isTrue();
        assertThat(t.path("variantes").asInt()).isEqualTo(3);
        assertThat(d(t.path("stockTienda"))).isEqualByComparingTo("5");
        assertThat(d(t.path("stockSede"))).isEqualByComparingTo("5");
        assertThat(d(t.path("precio"))).isEqualByComparingTo("35");
        assertThat(t.path("fotoId").asText()).isEqualTo(foto);
        assertThat(t.path("fotoProductoId").asText()).isEqualTo(mediana);
        assertThat(t.has("modeloId")).isFalse();
    }

    @Test
    void porReponerTraeSoloLoQueNoLlegaAlMinimo() {
        String gorra = productoCon("GORRA", "precio", 20, "stockMinimo", 5);
        ingresar(gorra, tienda, null, 2);
        String taza = productoCon("TAZA", "precio", 8, "stockMinimo", 5);
        ingresar(taza, tienda, null, 10);
        productoCon("LLAVERO", "precio", 3);

        JsonNode r = listar("?porReponer=true");
        assertThat(r.path("total").asInt()).isEqualTo(1);
        assertThat(codigos(r)).containsExactly("GORRA");
        JsonNode g = r.path("contenido").get(0);
        assertThat(g.path("porReponer").asBoolean()).isTrue();
        assertThat(d(g.path("stockMinimo"))).isEqualByComparingTo("5");
        JsonNode todas = listar("");
        assertThat(todas.path("total").asInt()).isEqualTo(3);
        assertThat(elementos(todas.path("contenido")).stream().filter(x -> x.path("porReponer").asBoolean()).toList())
                .hasSize(1);

        // Un modelo entra si alguna variante no llega a su mínimo; su mínimo es la suma
        String m = modelo("CAM-BAS", "Camiseta básica", 39, List.of("S", "M"));
        sql(baseDe(e.id()), "UPDATE producto SET stock_minimo = 2 WHERE modelo_id = '" + m + "'");
        ingresar(variante(m, "S"), tienda, null, 4);
        JsonNode conModelo = listar("?porReponer=true");
        assertThat(codigos(conModelo)).containsExactly("CAM-BAS", "GORRA");
        JsonNode modelo = conModelo.path("contenido").get(0);
        assertThat(modelo.path("porReponer").asBoolean()).isTrue();
        assertThat(d(modelo.path("stockMinimo"))).isEqualByComparingTo("4");
        assertThat(modelo.path("variantes").asInt()).isEqualTo(2);
    }

    @Test
    void esperanPrecioDiceQuienLoCreoYCuando() {
        String luis = usuario("Luis", Set.of("INVENTARIO:VER", "INVENTARIO:EDITAR"));
        exigir(post_("/api/v1/productos", luis, Map.of("codigo", "NUEVO", "nombre", "Taza nueva", "unidad", "UND")),
                201);
        productoCon("CON-PRECIO", "precio", 5);
        modelo("SIN-MOD", "Short sin precio", null, List.of("S", "M"));

        JsonNode r = listar(luis, "?sinPrecio=true");
        assertThat(codigos(r)).containsExactly("SIN-MOD", "NUEVO");
        for (JsonNode t : r.path("contenido")) {
            assertThat(t.path("sinPrecio").asBoolean()).as(t.toString()).isTrue();
            assertThat(t.has("precio")).isFalse();
            assertThat(t.path("creadoPor").path("id").asText()).isNotBlank();
            assertThat(t.path("creadoEn").asText()).isNotBlank();
        }
        JsonNode nuevo = r.path("contenido").get(1);
        assertThat(nuevo.path("creadoPor").path("nombre").asText()).isEqualTo("Luis");
        assertThat(r.path("contenido").get(0).path("creadoPor").path("nombre").asText()).isNotBlank();
        JsonNode conPrecio = unica("?sinPrecio=false");
        assertThat(conPrecio.path("codigo").asText()).isEqualTo("CON-PRECIO");
        assertThat(conPrecio.has("creadoPor")).isFalse();
        assertThat(conPrecio.has("creadoEn")).isFalse();

        // Si quien lo creó ya no está activo, llega sin nombre y la lista no falla
        sql(CONTROL, "UPDATE auth.membresia SET activo = false WHERE usuario_id = '"
                + nuevo.path("creadoPor").path("id").asText() + "'");
        JsonNode sinNombre = listar("?sinPrecio=true&q=taza").path("contenido").get(0);
        assertThat(sinNombre.path("creadoPor").has("nombre")).isFalse();
        assertThat(sinNombre.path("creadoPor").path("id").asText()).isNotBlank();
    }

    @Test
    void elLectorTraeElProductoExacto() {
        productoCon("GAS-1", "precio", 2);
        productoCon("GAS-10", "precio", 5, "nombre", "Gaseosa GAS-1 grande", "codigosBarras",
                List.of("7751234567890"));

        JsonNode barras = listar("?q=7751234567890");
        assertThat(barras.path("exacto").asBoolean()).isTrue();
        assertThat(barras.path("total").asInt()).isEqualTo(1);
        assertThat(codigos(barras)).containsExactly("GAS-10");
        JsonNode codigo = listar("?q=GAS-1");
        assertThat(codigo.path("exacto").asBoolean()).isTrue();
        assertThat(codigos(codigo)).containsExactly("GAS-1");
        assertThat(listar("?q=gas").path("contenido")).hasSize(2);
    }

    @Test
    void laVarianteLeidaSaleComoSuPropiaTarjeta() {
        String m = modelo("CAM-BAS", "Camiseta básica", 39, List.of("S", "M", "L"));
        String mediana = variante(m, "M");
        sql(baseDe(e.id()), "INSERT INTO producto_codigo_barras (producto_id, codigo) VALUES ('" + mediana
                + "', '7750000000017')");
        ingresar(mediana, tienda, null, 2);

        JsonNode r = listar("?q=7750000000017");
        assertThat(r.path("exacto").asBoolean()).isTrue();
        assertThat(r.path("contenido")).hasSize(1);
        JsonNode t = r.path("contenido").get(0);
        assertThat(t.path("tipo").asText()).isEqualTo("PRODUCTO");
        assertThat(t.path("id").asText()).isEqualTo(mediana);
        assertThat(t.path("modeloId").asText()).isEqualTo(m);
        assertThat(t.path("nombre").asText()).startsWith("Camiseta básica").isNotEqualTo("Camiseta básica");
        assertThat(d(t.path("stockTienda"))).isEqualByComparingTo("2");
        assertThat(t.has("variantes")).isFalse();

        JsonNode delModelo = listar("?q=CAM-BAS");
        assertThat(delModelo.path("exacto").asBoolean()).isTrue();
        assertThat(delModelo.path("contenido")).hasSize(1);
        assertThat(delModelo.path("contenido").get(0).path("tipo").asText()).isEqualTo("MODELO");
        assertThat(delModelo.path("contenido").get(0).path("variantes").asInt()).isEqualTo(3);
    }

    @Test
    void unProductoQueYaNoSeVendeNoEntraPorElLector() {
        String viejo = productoCon("VIEJO-9", "precio", 5, "codigosBarras", List.of("7759999999990"));
        productoCon("NUEVO-1", "precio", 5);
        sql(baseDe(e.id()), "UPDATE producto SET activo = false WHERE id = '" + viejo + "'");

        for (String q : List.of("VIEJO-9", "7759999999990")) {
            JsonNode r = listar("?q=" + q);
            assertThat(r.path("contenido")).as(q).isEmpty();
            assertThat(r.path("total").asInt()).isZero();
            assertThat(r.path("exacto").asBoolean()).isFalse();
        }
        JsonNode inactivo = listar("?estado=INACTIVOS&q=VIEJO-9");
        assertThat(inactivo.path("exacto").asBoolean()).isTrue();
        assertThat(inactivo.path("contenido").get(0).path("activo").asBoolean()).isFalse();
        assertThat(codigos(listar(""))).containsExactly("NUEVO-1");
    }

    @Test
    void unaSedeQueNoPuedeVerResponde403() {
        String norte = sedeNorte();
        String delCentro = deSede("Cira", sedeCentral(), Set.of("INVENTARIO:VER"));
        prohibida(get_(EXISTENCIAS + "?sedeId=" + norte, delCentro));
        exigir(get_(EXISTENCIAS, delCentro), 200);
    }

    // ---------- Filtros ----------

    @Test
    void laCategoriaIncluyeSusSubcategorias() {
        String ropa = categoria("Ropa", null);
        String polos = categoria("Polos", ropa);
        productoCon("POLO", "precio", 5, "categoriaId", polos);
        productoCon("CASACA", "precio", 5, "categoriaId", ropa);
        productoCon("TAZA", "precio", 5);

        assertThat(codigos(listar("?categoriaId=" + ropa))).containsExactlyInAnyOrder("POLO", "CASACA");
        assertThat(codigos(listar("?categoriaId=" + polos))).containsExactly("POLO");
        JsonNode polo = unica("?categoriaId=" + polos);
        assertThat(polo.path("categoriaId").asText()).isEqualTo(polos);
    }

    @Test
    void losInactivosSeListanAparte() {
        String viejo = productoCon("VIEJO", "precio", 5);
        productoCon("ACTUAL", "precio", 5);
        String m = modelo("CAM-BAS", "Camiseta básica", 39, List.of("S", "M", "L"));
        String cerrado = modelo("SHORT", "Short viejo", 25, List.of("S", "M"));
        String talla = variante(m, "L");
        sql(baseDe(e.id()), "UPDATE producto SET activo = false WHERE id IN ('" + viejo + "', '" + talla + "')");
        exigir(patch_(MODELOS + "/" + cerrado + "/estado", e.token(), Map.of("activo", false)), 200);

        // Un modelo activo sale solo entre los activos, con sus variantes activas; la talla inactiva no sale
        JsonNode activos = listar("?estado=ACTIVOS");
        assertThat(codigos(activos)).containsExactly("CAM-BAS", "ACTUAL");
        assertThat(activos.path("contenido").get(0).path("variantes").asInt()).isEqualTo(2);
        assertThat(activos.path("contenido").get(0).path("activo").asBoolean()).isTrue();
        // Un modelo inactivo sale solo entre los inactivos
        JsonNode inactivos = listar("?estado=INACTIVOS");
        assertThat(codigos(inactivos)).containsExactly("VIEJO", "SHORT");
        assertThat(inactivos.path("contenido").get(0).path("activo").asBoolean()).isFalse();
        JsonNode short_ = inactivos.path("contenido").get(1);
        assertThat(short_.path("tipo").asText()).isEqualTo("MODELO");
        assertThat(short_.path("activo").asBoolean()).isFalse();
        assertThat(short_.path("variantes").asInt()).isEqualTo(2);
        assertThat(listar("?estado=INACTIVOS&q=" + "CAM-BAS-L").path("contenido")).isEmpty();
        assertThat(listar("?estado=INACTIVOS&q=SHORT").path("exacto").asBoolean()).isTrue();
        assertThat(get_(EXISTENCIAS + "?estado=TODOS", e.token()).estado()).isEqualTo(400);
    }

    /** La lista de pendientes trae solo lo que queda sin precio después del precio de la sede. */
    @Test
    void esperanPrecioCuentaElPrecioFinal() {
        // (a) Un modelo con una talla sin precio y otra con precio tiene precio: no espera
        String m = modelo("MIXTO", "Modelo mixto", null, List.of("S", "M"));
        sql(baseDe(e.id()), "UPDATE producto SET sin_precio = false, precio = 40 WHERE id = '" + variante(m, "M")
                + "'");
        // (b) Un producto sin precio en la ficha pero con precio propio en la sede tampoco espera
        String conSede = productoCon("CON-SEDE");
        exigir(put_("/api/v1/productos/" + conSede + "/precios-sede/" + sedeCentral(), e.token(),
                Map.of("precio", 12)), 200);
        productoCon("PENDIENTE");
        String todoSinPrecio = modelo("SIN-MOD", "Short sin precio", null, List.of("S", "M"));

        JsonNode pendientes = listar("?sinPrecio=true");
        assertThat(codigos(pendientes)).containsExactly("PENDIENTE", "SIN-MOD");
        assertThat(pendientes.path("total").asInt()).isEqualTo(2);
        for (JsonNode t : pendientes.path("contenido")) {
            assertThat(t.path("sinPrecio").asBoolean()).as(t.toString()).isTrue();
            assertThat(t.has("precio")).isFalse();
            assertThat(t.path("creadoPor").path("id").asText()).isNotBlank();
        }
        JsonNode conPrecio = listar("?sinPrecio=false");
        assertThat(codigos(conPrecio)).containsExactly("MIXTO", "CON-SEDE");
        assertThat(d(conPrecio.path("contenido").get(0).path("precio"))).isEqualByComparingTo("40");
        assertThat(d(conPrecio.path("contenido").get(1).path("precio"))).isEqualByComparingTo("12");
        for (JsonNode t : conPrecio.path("contenido")) {
            assertThat(t.path("sinPrecio").asBoolean()).isFalse();
            assertThat(t.has("creadoPor")).isFalse();
        }
        // En otra sede el precio propio no vale: ahí sí espera
        String norte = sedeNorte();
        assertThat(codigos(listar("?sinPrecio=true&sedeId=" + norte))).containsExactly("CON-SEDE", "PENDIENTE",
                "SIN-MOD");
        // Con el lector, lo que no queda sin precio no entra en los pendientes
        assertThat(listar("?sinPrecio=true&q=CON-SEDE").path("contenido")).isEmpty();
        assertThat(codigos(listar("?sinPrecio=true&porReponer=true"))).isEmpty();
        assertThat(todoSinPrecio).isNotBlank();
    }

    @Test
    void losFiltrosSeAplicanAntesDePaginar() {
        sql(baseDe(e.id()), "INSERT INTO producto (id, codigo, nombre, unidad, costo, precio, stock_minimo, activo) "
                + "SELECT gen_random_uuid(), 'R' || n, 'Igual', 'UND', 1, 2, 5, true FROM generate_series(1, 23) n");
        sql(baseDe(e.id()), "INSERT INTO producto (id, codigo, nombre, unidad, costo, precio, stock_minimo, activo) "
                + "SELECT gen_random_uuid(), 'L' || n, 'Igual', 'UND', 1, 2, 0, true FROM generate_series(1, 30) n");
        List<String> vistas = new ArrayList<>();
        int[] tamanos = {10, 10, 3, 0};
        for (int i = 0; i < 4; i++) {
            JsonNode r = listar("?porReponer=true&tamano=10&pagina=" + i);
            assertThat(r.path("total").asInt()).isEqualTo(23);
            assertThat(r.path("pagina").asInt()).isEqualTo(i);
            assertThat(r.path("tamano").asInt()).isEqualTo(10);
            assertThat(r.path("contenido")).hasSize(tamanos[i]);
            r.path("contenido").forEach(t -> vistas.add(t.path("id").asText()));
        }
        assertThat(vistas).hasSize(23).doesNotHaveDuplicates();
        assertThat(listar("?tamano=500").path("tamano").asInt()).isEqualTo(100);
        assertThat(listar("?tamano=500").path("contenido")).hasSize(53);
    }
}
