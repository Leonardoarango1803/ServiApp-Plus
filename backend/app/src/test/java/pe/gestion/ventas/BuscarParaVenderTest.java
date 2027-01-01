package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.tiendaweb.PruebaTiendaWeb;

/** Cambio listar-ventas-y-buscar-para-vender: lo que ve quien solo puede vender al buscar productos. */
class BuscarParaVenderTest extends PruebaTiendaWeb {

    private static final String BUSCAR = VENTAS + "/productos";
    private static final String MODELOS = "/api/v1/modelos-producto";

    private String cajero;

    @BeforeEach
    void cajeroQueSoloVende() {
        cajero = usuario("Rosa", Set.of("VENTAS:CREAR"));
    }

    private JsonNode buscar(String filtros) {
        JsonNode r = exigir(get_(BUSCAR + filtros, cajero), 200);
        assertThat(r.toString().toLowerCase()).doesNotContain("costo").doesNotContain("margen");
        return r;
    }

    private JsonNode unico(String filtros) {
        JsonNode r = buscar(filtros);
        assertThat(r.path("contenido")).as(r.toString()).hasSize(1);
        return r.path("contenido").get(0);
    }

    private static List<String> codigos(JsonNode productos) {
        return elementos(productos).stream().map(p -> p.path("codigo").asText()).toList();
    }

    private String modelo(List<String> tallas, List<String> colores) {
        String m = exigir(post_(MODELOS, e.token(), new HashMap<>(Map.of("codigo", "POLO-BAS", "nombre", "Polo básico",
                "unidad", "UND", "precio", 39.00, "costo", 22.00, "atributos", List.of("TALLA", "COLOR")))), 201)
                .path("id").asText();
        exigir(post_(MODELOS + "/" + m + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", tallas, "COLOR", colores))), 200);
        return m;
    }

    @Test
    void elPrecioYElStockSonLosQueUsaraLaVenta() {
        String martillo = producto("MART-01", 20, 25, null, 10);
        String norte = sedeNorte();
        surtir(martillo, norte, 4, 20);
        exigir(put_("/api/v1/productos/" + martillo + "/precios-sede/" + norte, e.token(), Map.of("precio", 27)), 200);
        String delNorte = usuarioDeSedes("nora", norte);

        JsonNode t = exigir(get_(BUSCAR + "?q=MARTIL", delNorte), 200);
        assertThat(t.path("contenido")).isEmpty();
        JsonNode r = exigir(get_(BUSCAR + "?q=mart", delNorte), 200);
        assertThat(r.path("exacto").asBoolean()).isFalse();
        JsonNode p = r.path("contenido").get(0).path("productos").get(0);
        assertThat(r.path("contenido").get(0).has("modelo")).isFalse();
        assertThat(d(p.path("precio"))).isEqualByComparingTo("27");
        assertThat(d(p.path("stock"))).isEqualByComparingTo("4");
        assertThat(p.path("unidad").asText()).isEqualTo("UND");
        assertThat(p.has("otrosLugares")).isFalse();
        assertThat(r.toString().toLowerCase()).doesNotContain("costo");

        JsonNode venta = exigir(post_(VENTAS, delNorte, Map.of("lineas", List.of(linea(martillo, 1)), "pagos",
                List.of(pago("EFECTIVO", 27)))), 201);
        assertThat(venta.path("almacenId").asText()).isEqualTo(r.path("almacenId").asText());
        assertThat(d(unicoDe(delNorte, "?q=mart").path("stock"))).isEqualByComparingTo("3");
        assertThat(d(unicoDe(e.token(), "?q=mart&sedeId=" + sedeCentral()).path("precio"))).isEqualByComparingTo("25");
        assertThat(get_(BUSCAR + "?sedeId=" + sedeCentral(), delNorte).codigo()).isEqualTo("SEDE_NO_PERMITIDA");
    }

    private JsonNode unicoDe(String token, String filtros) {
        return exigir(get_(BUSCAR + filtros, token), 200).path("contenido").get(0).path("productos").get(0);
    }

    @Test
    void elLectorTraeSoloEseProducto() {
        producto("GAS-1", 1, 2, null, 5);
        exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "GAS-10", "nombre", "Gaseosa GAS-1 grande",
                "unidad", "UND", "costo", 1, "precio", 5, "codigosBarras", List.of("7751234567890"))), 201);

        JsonNode barras = buscar("?q=7751234567890");
        assertThat(barras.path("exacto").asBoolean()).isTrue();
        assertThat(codigos(barras.path("contenido").get(0).path("productos"))).containsExactly("GAS-10");
        JsonNode codigo = buscar("?q=GAS-1");
        assertThat(codigo.path("exacto").asBoolean()).isTrue();
        assertThat(codigo.path("total").asInt()).isEqualTo(1);
        assertThat(codigos(codigo.path("contenido").get(0).path("productos"))).containsExactly("GAS-1");
        assertThat(buscar("?q=gas").path("contenido")).hasSize(2);
    }

    @Test
    void sinPrecioYDesactivados() {
        exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "NUEVO", "nombre", "Taza nueva", "unidad", "UND",
                "costo", 1)), 201);
        String viejo = producto("VIEJO", 1, 5, null, 5);
        sql(baseDe(e.id()), "UPDATE producto SET activo = false WHERE id = '" + viejo + "'");

        JsonNode p = unico("?q=taza").path("productos").get(0);
        assertThat(p.path("sinPrecio").asBoolean()).isTrue();
        assertThat(p.has("precio")).isFalse();
        assertThat(buscar("?q=VIEJO").path("contenido")).isEmpty();
        assertThat(buscar("").path("total").asInt()).isEqualTo(1);
    }

    @Test
    void unModeloEsUnaSolaTarjeta() {
        String m = modelo(List.of("S", "M", "L", "XL"), List.of("AZU", "ROJ", "NEG"));
        producto("CAMISA", 20, 60, null, 3);
        String variante = exigir(get_("/api/v1/productos?q=POLO-BAS-M-AZU", e.token()), 200).path("contenido").get(0)
                .path("id").asText();
        ingreso(variante, "COMPRA", 7, 22);

        JsonNode tarjeta = unico("?q=polo");
        JsonNode modelo = tarjeta.path("modelo");
        assertThat(modelo.path("id").asText()).isEqualTo(m);
        assertThat(modelo.path("nombre").asText()).isEqualTo("Polo básico");
        assertThat(d(modelo.path("precioDesde"))).isEqualByComparingTo("39");
        assertThat(d(modelo.path("stock"))).isEqualByComparingTo("7");
        assertThat(modelo.path("variantes").asInt()).isEqualTo(12);
        assertThat(modelo.path("coinciden").asInt()).isEqualTo(12);
        assertThat(tarjeta.path("productos")).isEmpty();
        sql(baseDe(e.id()), "INSERT INTO stock (id, producto_id, almacen_id, cantidad) SELECT gen_random_uuid(), id, '"
                + tienda + "', -3 FROM producto WHERE codigo = 'POLO-BAS-L-AZU'");
        assertThat(d(unico("?q=polo").path("modelo").path("stock"))).isEqualByComparingTo("7");

        JsonNode azul = unico("?q=polo m azul");
        assertThat(azul.path("modelo").path("coinciden").asInt()).isEqualTo(1);
        assertThat(azul.path("modelo").path("variantes").asInt()).isEqualTo(12);
        assertThat(codigos(azul.path("productos"))).containsExactly("POLO-BAS-M-AZU");
        assertThat(azul.path("productos").get(0).path("atributos")).hasSize(2);
        assertThat(unico("?q=polo azul").path("productos")).hasSize(4);
        assertThat(buscar("?q=m").path("contenido")).as("la m no encuentra CAMISA").hasSize(1);

        JsonNode todas = unico("?modeloId=" + m);
        assertThat(todas.path("productos")).hasSize(12);
        assertThat(d(elementos(todas.path("productos")).stream().filter(p -> p.path("id").asText().equals(variante))
                .findFirst().orElseThrow().path("stock"))).isEqualByComparingTo("7");
        assertThat(get_(BUSCAR + "?modeloId=" + variante, cajero).estado()).isEqualTo(404);
        JsonNode exacto = unico("?q=POLO-BAS-M-AZU");
        assertThat(exacto.has("modelo")).isFalse();
        assertThat(exacto.path("productos").get(0).path("modeloId").asText()).isEqualTo(m);
    }

    @Test
    void lasPaginasNoRepitenNiSaltan() {
        modelo(List.of("S", "M"), List.of("AZU"));
        sql(baseDe(e.id()), "INSERT INTO producto (id, codigo, nombre, unidad, costo, precio, stock_minimo, activo) "
                + "SELECT gen_random_uuid(), 'X' || n, 'Igual', 'UND', 1, 2, 0, true FROM generate_series(1, 29) n");
        List<String> vistas = new ArrayList<>();
        int[] tamanos = {20, 10, 0};
        for (int i = 0; i < 3; i++) {
            JsonNode r = buscar("?tamano=20&pagina=" + i);
            assertThat(r.path("total").asInt()).isEqualTo(30);
            assertThat(r.path("contenido")).hasSize(tamanos[i]);
            r.path("contenido").forEach(t -> vistas.add(t.has("modelo") ? t.path("modelo").path("id").asText()
                    : t.path("productos").get(0).path("id").asText()));
        }
        assertThat(vistas).hasSize(30).doesNotHaveDuplicates();
    }

    @Test
    void sinStockDiceDondeHay() {
        String p = producto("LLAVE", 5, 9, null, 0.5);
        exigir(post_("/api/v1/ventas", e.token(), Map.of("lineas", List.of(linea(p, 0.5)), "pagos",
                List.of(pago("EFECTIVO", 4.5)))), 201);
        String norte = sedeNorte();
        surtir(p, norte, 3, 5);
        String deposito = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "DEP", "nombre",
                "Almacén de atrás", "tipo", "SECUNDARIO", "sedeId", sedeCentral())), 201).path("id").asText();
        exigir(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", deposito, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", p, "cantidad", 8, "costoUnitario", 5)))), 201);

        JsonNode v = unico("?q=LLAVE").path("productos").get(0);
        assertThat(d(v.path("stock"))).isEqualByComparingTo("0");
        JsonNode otros = v.path("otrosLugares");
        assertThat(otros).hasSize(2);
        assertThat(otros.get(0).path("almacen").asText()).isEqualTo("Almacén de atrás");
        assertThat(d(otros.get(0).path("cantidad"))).isEqualByComparingTo("8");
        assertThat(otros.get(1).path("sede").asText()).isEqualTo("Norte");
        assertThat(otros.get(1).has("almacen")).isFalse();
        assertThat(d(otros.get(1).path("cantidad"))).isEqualByComparingTo("3");
    }

    /** La venta saca solo lo que no está en una ubicación: lo del estante no se ofrece como disponible. */
    @Test
    void loQueEstaEnUnEstanteNoSeCuentaParaVender() {
        String p = producto("SIERRA", 5, 9, null, 1);
        String estante = exigir(post_("/api/v1/almacenes/" + tienda + "/ubicaciones", e.token(),
                Map.of("codigo", "A", "nombre", "Góndola A")), 201).path("id").asText();
        exigir(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tienda, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", p, "cantidad", 5, "costoUnitario", 5,
                        "ubicacionId", estante)))), 201);
        assertThat(d(unico("?q=SIERRA").path("productos").get(0).path("stock"))).isEqualByComparingTo("1");

        Map<String, Object> una = Map.of("lineas", List.of(linea(p, 1)), "pagos", List.of(pago("EFECTIVO", 9)));
        exigir(post_(VENTAS, cajero, una), 201);
        JsonNode v = unico("?q=SIERRA").path("productos").get(0);
        assertThat(d(v.path("stock"))).isEqualByComparingTo("0");
        assertThat(v.path("otrosLugares")).hasSize(1);
        assertThat(v.path("otrosLugares").get(0).path("ubicacion").asText()).contains("Góndola A");
        assertThat(d(v.path("otrosLugares").get(0).path("cantidad"))).isEqualByComparingTo("5");
        assertThat(post_(VENTAS, cajero, una).codigo()).isEqualTo("STOCK_INSUFICIENTE");
    }

    @Test
    void categoriasYFotosParaQuienVende() throws Exception {
        String ropa = categoria("Ropa", null);
        String polos = categoria("Polos", ropa);
        String p = producto("POLO", 20, 50, polos, 5);
        producto("TAZA", 2, 5, null, 5);
        exigir(subirFoto(p, png(300, 300), e.token()), 201);

        assertThat(exigir(get_("/api/v1/categorias", cajero), 200).toString()).contains("Polos");
        JsonNode v = unico("?categoriaId=" + ropa).path("productos").get(0);
        assertThat(v.path("codigo").asText()).isEqualTo("POLO");
        String foto = v.path("fotoId").asText();
        String fotos = "/api/v1/productos/" + p + "/fotos";
        assertThat(exigir(get_(fotos, cajero), 200).get(0).path("id").asText()).isEqualTo(foto);
        mvc.perform(get(fotos + "/" + foto)
                .header("Authorization", "Bearer " + cajero))
                .andExpect(status().isOk());

        for (Respuesta r : List.of(get_("/api/v1/productos/" + p, cajero), get_("/api/v1/productos", cajero),
                get_("/api/v1/inventario/productos/" + p + "/kardex", cajero),
                post_("/api/v1/categorias", cajero, Map.of("nombre", "Otra")),
                ejecutar(multipart(fotos).file(new MockMultipartFile("archivo", "foto.png", MediaType.IMAGE_PNG_VALUE,
                        png(300, 300))), cajero, null),
                get_(BUSCAR, usuario("Alma", Set.of("INVENTARIO:VER", "VENTAS:VER"))))) {
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
            assertThat(r.codigo()).isEqualTo("PERMISO_DENEGADO");
        }
    }

    @Test
    void losCaracteresDeControlSeRechazan() {
        assertThat(ejecutar(get(BUSCAR).param("q", "a\0b"), cajero, null).estado()).isEqualTo(400);
        assertThat(ejecutar(get(VENTAS).param("medioPago", "YA\0PE"), e.token(), null).estado()).isEqualTo(400);
    }

    @Test
    void soloReporteDiarioNoBusca() {
        modoVentas("REPORTE_DIARIO");
        assertThat(get_(BUSCAR, cajero).codigo()).isEqualTo("MODO_VENTAS_NO_PERMITE");
        assertThat(exigir(get_(VENTAS, e.token()), 200).path("total").asInt()).isZero();
    }

    @Test
    void losTextosRarosNoFallan() {
        producto("POLO", 20, 50, null, 5);
        for (String q : List.of("%", "_", "\\", "'", ":a", "?1", "(", "ñ", "polo polo polo")) {
            exigir(ejecutar(get(BUSCAR)
                    .param("q", q), cajero, null), 200);
        }
        assertThat(ejecutar(get(BUSCAR)
                .param("q", "a ".repeat(100)), cajero, null).estado()).isEqualTo(400);
    }
}
