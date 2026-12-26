package pe.gestion.catalogo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.simuladores.PruebaSimuladores;

/** Cambio variantes-de-producto: atributos, modelos, generación, herencia, búsqueda, matriz y promoción por modelo. */
class VariantesTest extends PruebaSimuladores {

    private static final String MODELOS = "/api/v1/modelos-producto";
    private static final String ATRIBUTOS = "/api/v1/atributos-variante";

    private Map<String, Object> datosModelo(String codigo, String nombre, Object precio, Object costo, String categoria,
                                            List<String> atributos) {
        Map<String, Object> m = new HashMap<>(Map.of("codigo", codigo, "nombre", nombre, "unidad", "UND",
                "precio", precio, "costo", costo, "atributos", atributos));
        if (categoria != null) m.put("categoriaId", categoria);
        return m;
    }

    private String poloBasico(String categoria) {
        JsonNode m = exigir(post_(MODELOS, e.token(), datosModelo("POLO-BAS", "Polo básico", 40.00, 22.00, categoria,
                List.of("TALLA", "COLOR"))), 201);
        return m.path("id").asText();
    }

    private JsonNode generar(String modelo, List<String> tallas, List<String> colores) {
        return exigir(post_(MODELOS + "/" + modelo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", tallas, "COLOR", colores))), 200);
    }

    private static String id(JsonNode generacion, String codigo) {
        for (JsonNode v : generacion.path("creadas")) {
            if (v.path("codigo").asText().equals(codigo)) return v.path("id").asText();
        }
        throw new AssertionError("No se creó " + codigo + ": " + generacion);
    }

    /** Códigos de primer nivel de una lista (sin los de los atributos anidados). */
    private static List<String> codigos(JsonNode lista) {
        List<String> r = new java.util.ArrayList<>();
        lista.forEach(x -> r.add(x.path("codigo").asText()));
        return r;
    }

    private JsonNode productoPorId(String id) {
        return exigir(get_("/api/v1/productos/" + id, e.token()), 200);
    }

    private JsonNode atributo(String codigo) {
        for (JsonNode a : exigir(get_(ATRIBUTOS, e.token()), 200)) {
            if (a.path("codigo").asText().equals(codigo)) return a;
        }
        throw new AssertionError("Sin atributo " + codigo);
    }

    private static String valor(JsonNode atributo, String codigo) {
        for (JsonNode v : atributo.path("valores")) {
            if (v.path("codigo").asText().equals(codigo)) return v.path("id").asText();
        }
        throw new AssertionError("Sin valor " + codigo);
    }

    // ---------- Atributos de variantes ----------

    @Test
    void atributosSembradosYTallaNumerica() {
        JsonNode talla = atributo("TALLA");
        assertThat(talla.path("valores").findValuesAsText("codigo")).containsExactly("XS", "S", "M", "L", "XL", "XXL");
        assertThat(atributo("COLOR").path("valores").findValuesAsText("nombre")).contains("Negro", "Blanco");

        String tallaId = talla.path("id").asText();
        JsonNode nuevo = exigir(post_(ATRIBUTOS + "/" + tallaId + "/valores", e.token(),
                Map.of("codigo", "38", "nombre", "38")), 201);
        assertThat(nuevo.path("orden").asInt()).isEqualTo(7);
        assertThat(atributo("TALLA").path("valores").findValuesAsText("codigo"))
                .containsExactly("XS", "S", "M", "L", "XL", "XXL", "38");
        assertThat(post_(ATRIBUTOS + "/" + tallaId + "/valores", e.token(),
                Map.of("codigo", "38", "nombre", "Otra")).estado()).isEqualTo(409);
        assertThat(post_(ATRIBUTOS, e.token(), Map.of("codigo", "TALLA", "nombre", "X")).estado())
                .isEqualTo(409);

        // Un valor sin uso se elimina
        assertThat(delete_(ATRIBUTOS + "/" + tallaId + "/valores/" + nuevo.path("id").asText(), e.token())
                .estado()).isEqualTo(204);
        assertThat(atributo("TALLA").path("valores").findValuesAsText("codigo")).doesNotContain("38");
    }

    @Test
    void valorEnUsoSoloSeDesactivaYRenombrarloActualizaLasVariantes() {
        String modelo = poloBasico(null);
        JsonNode g = generar(modelo, List.of("S"), List.of("NEG", "BLA"));
        JsonNode color = atributo("COLOR");
        String colorId = color.path("id").asText();
        String negro = valor(color, "NEG");

        Respuesta enUso = delete_(ATRIBUTOS + "/" + colorId + "/valores/" + negro, e.token());
        assertThat(enUso.estado()).isEqualTo(409);
        assertThat(enUso.codigo()).isEqualTo("VALOR_EN_USO");

        exigir(put_(ATRIBUTOS + "/" + colorId + "/valores/" + negro, e.token(),
                Map.of("nombre", "Negro azabache", "activo", false)), 200);
        assertThat(productoPorId(id(g, "POLO-BAS-S-NEG")).path("nombre").asText())
                .isEqualTo("Polo básico S Negro azabache");
        // Inactivo: ya no se usa para generar
        assertThat(post_(MODELOS + "/" + modelo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", List.of("M"), "COLOR", List.of("NEG")))).estado()).isEqualTo(400);
    }

    // ---------- Modelos y generación ----------

    @Test
    void modeloGeneracionYTallaAgregadaDespues() {
        String polos = categoria("Polos", null);
        JsonNode m = exigir(post_(MODELOS, e.token(), datosModelo("POLO-BAS", "Polo básico", 40.00, 22.00, polos,
                List.of("TALLA", "COLOR"))), 201);
        assertThat(m.path("cantidadVariantes").asLong()).isZero();
        assertThat(m.path("atributos").findValuesAsText("codigo")).containsExactly("TALLA", "COLOR");
        String modelo = m.path("id").asText();
        assertThat(post_(MODELOS, e.token(), datosModelo("POLO-BAS", "Otro", 1, 1, null, List.of("TALLA"))).estado())
                .isEqualTo(409);

        JsonNode seis = generar(modelo, List.of("S", "M", "L"), List.of("NEG", "BLA"));
        assertThat(seis.path("creadas")).hasSize(6);
        assertThat(seis.path("omitidas")).isEmpty();
        JsonNode mNegro = productoPorId(id(seis, "POLO-BAS-M-NEG"));
        assertThat(mNegro.path("nombre").asText()).isEqualTo("Polo básico M Negro");
        assertThat(mNegro.path("precio").decimalValue()).isEqualByComparingTo("40.00");
        assertThat(mNegro.path("costo").decimalValue()).isEqualByComparingTo("22.00");
        assertThat(mNegro.path("categoriaId").asText()).isEqualTo(polos);
        assertThat(mNegro.path("modeloId").asText()).isEqualTo(modelo);

        // Con un código ya usado, esa combinación se informa y el resto se crea
        exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "POLO-BAS-XL-BLA", "nombre", "Suelto",
                "unidad", "UND", "costo", 1, "precio", 2)), 201);
        JsonNode xl = generar(modelo, List.of("S", "M", "L", "XL"), List.of("NEG", "BLA"));
        assertThat(codigos(xl.path("creadas"))).containsExactly("POLO-BAS-XL-NEG");
        assertThat(xl.path("omitidas")).hasSize(1);
        assertThat(xl.path("omitidas").get(0).path("codigo").asText()).isEqualTo("POLO-BAS-XL-BLA");
        assertThat(xl.path("omitidas").get(0).path("motivo").asText()).isEqualTo("CODIGO_EXISTENTE");
        assertThat(exigir(get_(MODELOS + "/" + modelo, e.token()), 200).path("variantes")).hasSize(7);

        // Los atributos no cambian mientras tenga variantes
        Respuesta fijo = put_(MODELOS + "/" + modelo, e.token(), datosModelo("POLO-BAS", "Polo básico", 40, 22, polos,
                List.of("TALLA")));
        assertThat(fijo.estado()).isEqualTo(409);
        assertThat(fijo.codigo()).isEqualTo("MODELO_CON_VARIANTES");
    }

    @Test
    void tope200Combinaciones() {
        String tallaId = atributo("TALLA").path("id").asText();
        exigir(post_(ATRIBUTOS + "/" + tallaId + "/valores", e.token(), Map.of("codigo", "38", "nombre", "38")),
                201);
        String manga = exigir(post_(ATRIBUTOS, e.token(), Map.of("codigo", "MANGA", "nombre", "Manga")), 201)
                .path("id").asText();
        for (String v : List.of("CORTA", "LARGA", "SISA")) {
            exigir(post_(ATRIBUTOS + "/" + manga + "/valores", e.token(), Map.of("codigo", v, "nombre", v)), 201);
        }
        String modelo = exigir(post_(MODELOS, e.token(), datosModelo("CAM", "Camisa", 50, 30, null,
                List.of("TALLA", "COLOR", "MANGA"))), 201).path("id").asText();
        List<String> colores = atributo("COLOR").path("valores").findValuesAsText("codigo");
        Respuesta r = post_(MODELOS + "/" + modelo + "/variantes/generacion", e.token(), Map.of("valores", Map.of(
                "TALLA", List.of("XS", "S", "M", "L", "XL", "XXL", "38"), "COLOR", colores,
                "MANGA", List.of("CORTA", "LARGA", "SISA"))));
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("DEMASIADAS_VARIANTES");
        assertThat(exigir(get_(MODELOS + "/" + modelo, e.token()), 200).path("variantes")).isEmpty();

        // Un cuarto atributo no se admite
        assertThat(post_(MODELOS, e.token(), datosModelo("X", "X", 1, 1, null,
                List.of("TALLA", "COLOR", "MANGA", "TALLA"))).estado()).isEqualTo(400);
    }

    // ---------- Topes antes de armar combinaciones (limitar-combinaciones-variantes) ----------

    /** Crea un atributo con {@code n} valores (V1, V2, ...) y devuelve sus códigos. */
    private List<String> atributoConValores(String codigo, int n) {
        String id = exigir(post_(ATRIBUTOS, e.token(), Map.of("codigo", codigo, "nombre", codigo)), 201)
                .path("id").asText();
        List<String> codigos = new java.util.ArrayList<>();
        for (int i = 1; i <= n; i++) {
            exigir(post_(ATRIBUTOS + "/" + id + "/valores", e.token(), Map.of("codigo", "V" + i, "nombre", "V" + i)),
                    201);
            codigos.add("V" + i);
        }
        return codigos;
    }

    @Test
    void topeDeCienValoresPorAtributo() {
        atributoConValores("SABOR", 100);
        String id = atributo("SABOR").path("id").asText();
        Respuesta r = post_(ATRIBUTOS + "/" + id + "/valores", e.token(), Map.of("codigo", "V101", "nombre", "V101"));
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("DEMASIADOS_VALORES");
        assertThat(atributo("SABOR").path("valores")).hasSize(100);
    }

    @Test
    void generacionRechazaElProductoAntesDeArmarlo() {
        List<String> a = atributoConValores("AA", 30);
        List<String> b = atributoConValores("BB", 30);
        List<String> c = atributoConValores("CC", 30);
        String modelo = exigir(post_(MODELOS, e.token(), datosModelo("CUBO", "Cubo", 10, 5, null,
                List.of("AA", "BB", "CC"))), 201).path("id").asText();
        Respuesta r = post_(MODELOS + "/" + modelo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("AA", a, "BB", b, "CC", c)));
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("DEMASIADAS_VARIANTES");
        assertThat(r.cuerpo().path("cantidad").asLong()).isEqualTo(27000);
        assertThat(exigir(get_(MODELOS + "/" + modelo, e.token()), 200).path("variantes")).isEmpty();
    }

    @Test
    void generacionCuentaLasCombinacionesQueYaExisten() {
        List<String> a = atributoConValores("AA", 15);
        List<String> b = atributoConValores("BB", 20);
        String modelo = exigir(post_(MODELOS, e.token(), datosModelo("PLANO", "Plano", 10, 5, null,
                List.of("AA", "BB"))), 201).path("id").asText();
        JsonNode primera = exigir(post_(MODELOS + "/" + modelo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("AA", a, "BB", b.subList(0, 10)))), 200);
        assertThat(primera.path("creadas")).hasSize(150);
        JsonNode segunda = exigir(post_(MODELOS + "/" + modelo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("AA", a, "BB", b))), 200);
        assertThat(segunda.path("creadas")).hasSize(150);
        assertThat(exigir(get_(MODELOS + "/" + modelo, e.token()), 200).path("variantes")).hasSize(300);
    }

    @Test
    void generacionRechazaMasDeCienCodigosPorAtributo() {
        String modelo = poloBasico(null);
        List<String> repetidos = java.util.Collections.nCopies(101, "S");
        Respuesta r = post_(MODELOS + "/" + modelo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", repetidos, "COLOR", List.of("NEG"))));
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.cuerpo().path("errores").findValuesAsText("campo")).contains("valores");
        assertThat(exigir(get_(MODELOS + "/" + modelo, e.token()), 200).path("variantes")).isEmpty();
    }

    @Test
    void matrizDemasiadoGrandeSeRechazaAntesDeArmarla() {
        List<String> a = atributoConValores("AA", 20);
        List<String> b = atributoConValores("BB", 20);
        List<String> c = atributoConValores("CC", 20);
        String modelo = exigir(post_(MODELOS, e.token(), datosModelo("DIAG", "Diagonal", 10, 5, null,
                List.of("AA", "BB", "CC"))), 201).path("id").asText();
        for (int i = 0; i < 20; i++) {
            exigir(post_(MODELOS + "/" + modelo + "/variantes/generacion", e.token(), Map.of("valores",
                    Map.of("AA", List.of(a.get(i)), "BB", List.of(b.get(i)), "CC", List.of(c.get(i))))), 200);
        }
        Respuesta r = get_(MODELOS + "/" + modelo + "/matriz-stock", e.token());
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("MATRIZ_DEMASIADO_GRANDE");
        assertThat(r.cuerpo().path("celdas").asLong()).isEqualTo(8000);
    }

    // ---------- Herencia y precio propio ----------

    @Test
    void herenciaDelModeloYPrecioPropio() {
        String polos = categoria("Polos", null);
        String ropa = categoria("Ropa", null);
        String modelo = poloBasico(polos);
        JsonNode g = generar(modelo, List.of("M", "XXL"), List.of("NEG"));
        String m = id(g, "POLO-BAS-M-NEG");
        String xxl = id(g, "POLO-BAS-XXL-NEG");

        JsonNode propio = exigir(put_(MODELOS + "/" + modelo + "/variantes/" + xxl + "/precio-propio", e.token(),
                Map.of("precio", 45.00)), 200);
        assertThat(propio.path("precioPropio").asBoolean()).isTrue();

        Map<String, Object> cambios = datosModelo("POLO-BAS", "Polo clásico", 42.00, 22.00, ropa,
                List.of("TALLA", "COLOR"));
        cambios.put("descripcion", "Algodón peinado");
        exigir(put_(MODELOS + "/" + modelo, e.token(), cambios), 200);

        JsonNode pm = productoPorId(m);
        assertThat(pm.path("precio").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(pm.path("nombre").asText()).isEqualTo("Polo clásico M Negro");
        assertThat(pm.path("categoriaId").asText()).isEqualTo(ropa);
        assertThat(pm.path("descripcion").asText()).isEqualTo("Algodón peinado");
        assertThat(productoPorId(xxl).path("precio").decimalValue()).isEqualByComparingTo("45.00");
        assertThat(exigir(get_(PRECIOS + "/productos/" + m + "/historial", e.token()), 200).findValuesAsText("origen"))
                .contains("MODELO");

        // Editar la variante no rompe la herencia; un precio distinto queda como propio
        Map<String, Object> edicion = new HashMap<>(Map.of("codigo", "POLO-BAS-M-NEG", "nombre", "Otro nombre",
                "unidad", "UND", "costo", 22, "precio", 39.90, "categoriaId", polos));
        exigir(put_("/api/v1/productos/" + m, e.token(), edicion), 200);
        pm = productoPorId(m);
        assertThat(pm.path("nombre").asText()).isEqualTo("Polo clásico M Negro");
        assertThat(pm.path("categoriaId").asText()).isEqualTo(ropa);
        assertThat(pm.path("precioPropio").asBoolean()).isTrue();

        // Volver al precio del modelo
        JsonNode heredado = exigir(delete_(MODELOS + "/" + modelo + "/variantes/" + m + "/precio-propio", e.token()),
                200);
        assertThat(heredado.path("precioPropio").asBoolean()).isFalse();
        assertThat(heredado.path("precio").decimalValue()).isEqualByComparingTo("42.00");

        // Desactivar el modelo desactiva sus variantes
        exigir(patch_(MODELOS + "/" + modelo + "/estado", e.token(), Map.of("activo", false)), 200);
        assertThat(productoPorId(m).path("activo").asBoolean()).isFalse();
        Respuesta activar = patch_("/api/v1/productos/" + m + "/estado", e.token(), Map.of("activo", true));
        assertThat(activar.estado()).isEqualTo(422);
        assertThat(activar.codigo()).isEqualTo("MODELO_INACTIVO");
    }

    // ---------- Búsqueda ----------

    @Test
    void busquedaPorModeloYAtributos() {
        String modelo = poloBasico(null);
        generar(modelo, List.of("S", "M", "L"), List.of("NEG", "BLA"));
        producto("CAMISA", 10, 20, null, null);

        JsonNode r = exigir(get_("/api/v1/productos?q=polo basico negro m", e.token()), 200);
        assertThat(r.path("total").asLong()).isEqualTo(1);
        JsonNode v = r.path("contenido").get(0);
        assertThat(v.path("nombre").asText()).isEqualTo("Polo básico M Negro");
        assertThat(v.path("modeloId").asText()).isEqualTo(modelo);
        assertThat(v.path("atributos").findValuesAsText("atributo")).containsExactly("TALLA", "COLOR");
        assertThat(v.path("atributos").findValuesAsText("codigo")).containsExactly("M", "NEG");
        assertThat(v.path("atributos").get(1).path("nombre").asText()).isEqualTo("Negro");

        assertThat(exigir(get_("/api/v1/productos?q=NEGRO Pólo", e.token()), 200).path("total").asLong())
                .isEqualTo(3);
        assertThat(exigir(get_("/api/v1/productos?modeloId=" + modelo, e.token()), 200).path("total").asLong())
                .isEqualTo(6);
        assertThat(exigir(get_(MODELOS + "?q=pólo", e.token()), 200)).hasSize(1);
    }

    // ---------- Matriz de stock ----------

    @Test
    void matrizTallaPorColor() {
        String modelo = poloBasico(null);
        JsonNode g = generar(modelo, List.of("S", "M"), List.of("NEG", "BLA"));
        ingreso(id(g, "POLO-BAS-S-NEG"), "INVENTARIO_INICIAL", 3, 22);
        ingreso(id(g, "POLO-BAS-M-BLA"), "INVENTARIO_INICIAL", 5, 22);

        JsonNode m = exigir(get_(MODELOS + "/" + modelo + "/matriz-stock?almacenId=" + tienda, e.token()), 200);
        assertThat(m.path("atributoFilas").asText()).isEqualTo("TALLA");
        assertThat(m.path("atributoColumnas").asText()).isEqualTo("COLOR");
        assertThat(m.path("total").decimalValue()).isEqualByComparingTo("8");
        JsonNode matriz = m.path("matrices").get(0);
        assertThat(matriz.path("columnas").findValuesAsText("codigo")).containsExactly("NEG", "BLA");
        assertThat(matriz.path("totalesColumna").get(0).decimalValue()).isEqualByComparingTo("3");
        assertThat(matriz.path("totalesColumna").get(1).decimalValue()).isEqualByComparingTo("5");
        JsonNode filaM = matriz.path("filas").get(1);
        assertThat(filaM.path("valor").path("codigo").asText()).isEqualTo("M");
        assertThat(filaM.path("celdas").get(0).path("stock").decimalValue()).isEqualByComparingTo("0");
        assertThat(filaM.path("celdas").get(1).path("stock").decimalValue()).isEqualByComparingTo("5");
        assertThat(filaM.path("total").decimalValue()).isEqualByComparingTo("5");

        // Combinación inexistente e inactiva
        generar(modelo, List.of("L"), List.of("NEG"));
        exigir(patch_("/api/v1/productos/" + id(g, "POLO-BAS-S-BLA") + "/estado", e.token(), Map.of("activo", false)),
                200);
        JsonNode todos = exigir(get_(MODELOS + "/" + modelo + "/matriz-stock", e.token()), 200).path("matrices").get(0);
        JsonNode filaL = todos.path("filas").get(2);
        assertThat(filaL.path("celdas").get(1).path("estado").asText()).isEqualTo("NO_EXISTE");
        assertThat(todos.path("filas").get(0).path("celdas").get(1).path("estado").asText()).isEqualTo("INACTIVA");
    }

    // ---------- Punta a punta ----------

    @Test
    void puntaAPuntaConVentaMatrizYPromocionPorModelo() {
        String polos = categoria("Polos", null);
        String modelo = poloBasico(polos);
        JsonNode g = generar(modelo, List.of("S", "M", "XXL"), List.of("NEG", "BLA"));
        String mNeg = id(g, "POLO-BAS-M-NEG");
        String mBla = id(g, "POLO-BAS-M-BLA");
        String xxl = id(g, "POLO-BAS-XXL-NEG");
        exigir(put_(MODELOS + "/" + modelo + "/variantes/" + xxl + "/precio-propio", e.token(), Map.of("precio", 45)), 200);
        ingreso(mNeg, "INVENTARIO_INICIAL", 10, 22);
        ingreso(mBla, "INVENTARIO_INICIAL", 4, 22);
        ingreso(xxl, "INVENTARIO_INICIAL", 2, 22);

        // Vender una M Negro baja solo esa variante
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(mNeg, 1)), null, 40)), 201);
        JsonNode m = exigir(get_(MODELOS + "/" + modelo + "/matriz-stock", e.token()), 200);
        assertThat(m.path("total").decimalValue()).isEqualByComparingTo("15");
        JsonNode filaM = m.path("matrices").get(0).path("filas").get(1);
        assertThat(filaM.path("celdas").get(0).path("stock").decimalValue()).isEqualByComparingTo("9");
        assertThat(filaM.path("celdas").get(1).path("stock").decimalValue()).isEqualByComparingTo("4");

        // Promoción por modelo; la talla XL se genera después y también entra
        Map<String, Object> fin = promocion("Fin de temporada", "DESCUENTO",
                Map.of("porcentaje", 20, "modelos", List.of(modelo)));
        JsonNode promo = exigir(post_(PROMOCIONES, e.token(), fin), 201);
        assertThat(promo.path("modelos").get(0).asText()).isEqualTo(modelo);
        String xl = id(generar(modelo, List.of("XL"), List.of("NEG")), "POLO-BAS-XL-NEG");
        ingreso(xl, "INVENTARIO_INICIAL", 3, 22);
        JsonNode v = exigir(post_(VENTAS, e.token(), venta(List.of(linea(xl, 1), linea(xxl, 1)), null, 68)), 201);
        assertThat(v.path("lineas").get(0).path("promocion").asText()).isEqualTo("Fin de temporada");
        assertThat(v.path("lineas").get(0).path("descuento").decimalValue()).isEqualByComparingTo("8.00");
        assertThat(v.path("lineas").get(1).path("descuento").decimalValue()).isEqualByComparingTo("9.00");
        assertThat(v.path("total").decimalValue()).isEqualByComparingTo("68.00");

        // Un modelo inexistente no se acepta
        Map<String, Object> mala = promocion("Mala", "DESCUENTO",
                Map.of("porcentaje", 5, "modelos", List.of(java.util.UUID.randomUUID().toString())));
        assertThat(post_(PROMOCIONES, e.token(), mala).estado()).isEqualTo(400);

        // El simulador acepta el mismo alcance
        JsonNode s = simularPromocion(Map.of("promocion", promocion("Simulada", "DESCUENTO",
                Map.of("porcentaje", 20, "modelos", List.of(modelo))), "aumento", 10));
        assertThat(codigos(s.path("productos")))
                .contains("POLO-BAS-M-NEG", "POLO-BAS-XL-NEG", "POLO-BAS-XXL-NEG").hasSize(7);
    }
}
