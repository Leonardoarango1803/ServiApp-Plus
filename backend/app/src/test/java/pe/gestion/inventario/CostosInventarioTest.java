package pe.gestion.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.precios.PruebaPrecios;

/** Cambio ocultar-costo-en-inventario: productos, modelos, movimientos, kárdex y traslados sin costos para quien no puede verlos. */
class CostosInventarioTest extends PruebaPrecios {

    private static final String PRODUCTOS = "/api/v1/productos";
    private static final String MODELOS = "/api/v1/modelos-producto";
    private static final String INVENTARIO = "/api/v1/inventario";
    private static final Set<String> DE_COSTO = Set.of("costo", "margen", "margenPorcentaje", "MARGEN_NEGATIVO",
            "costoUnitario", "costoPromedio", "costoDiferencia", "costoTotal");

    /** Los campos de costo que trae una respuesta, a cualquier profundidad. */
    private static Set<String> costos(JsonNode n) {
        Set<String> vistos = new TreeSet<>();
        n.fieldNames().forEachRemaining(c -> {
            if (DE_COSTO.contains(c)) vistos.add(c);
        });
        if (n.isTextual() && DE_COSTO.contains(n.asText())) vistos.add(n.asText());
        n.forEach(h -> vistos.addAll(costos(h)));
        return vistos;
    }

    private JsonNode sinCostos(Respuesta r, int estado) {
        JsonNode n = exigir(r, estado);
        assertThat(costos(n)).as(n.toString()).isEmpty();
        return n;
    }

    /** La misma consulta: sin costos para la persona, con ellos para quien administra. */
    private JsonNode reservada(String url, String token, String... campos) {
        assertThat(costos(exigir(get_(url, e.token()), 200))).as(url).contains(campos);
        return sinCostos(get_(url, token), 200);
    }

    /** Opera el inventario en todas las sedes, sin ver costos ni poner precios. */
    private String operaSinCostos(String nombre) {
        return usuario(nombre, Set.of("INVENTARIO:VER", "INVENTARIO:EDITAR", "INVENTARIO:INGRESAR", "INVENTARIO:SALIDA",
                "INVENTARIO:TRANSFERIR", "INVENTARIO:AJUSTAR", "INVENTARIO:REVERTIR", "INVENTARIO:TRASLADAR",
                "INVENTARIO:RECIBIR", "CONFIGURACION:TODAS_LAS_SEDES"));
    }

    private static Map<String, Object> ficha(String codigo, Object... extra) {
        Map<String, Object> m = mapa(extra);
        m.put("codigo", codigo);
        m.put("nombre", "Producto " + codigo);
        m.put("unidad", "UND");
        return m;
    }

    private String crear(String codigo, Object costo, Object precio) {
        return exigir(post_(PRODUCTOS, e.token(), ficha(codigo, "costo", costo, "precio", precio)), 201)
                .path("id").asText();
    }

    private Map<String, Object> entrada(String producto, Object cantidad, Object costo) {
        return Map.of("almacenId", tienda, "motivo", "COMPRA", "lineas",
                List.of(Map.of("productoId", producto, "cantidad", cantidad, "costoUnitario", costo)));
    }

    private Respuesta conClave(String token, String clave, Object cuerpo) {
        return ejecutar(post(INVENTARIO + "/ingresos").header("Idempotency-Key", clave), token, cuerpo);
    }

    // ---------- Ficha ----------

    @Test
    void laFichaDelProductoReservaElCostoYElMargen() {
        String id = crear("MART-01", 18, 25);
        String bajo = crear("BAJO", 18, 15);
        String cajero = usuario("Caja", Set.of("INVENTARIO:VER", "VENTAS:VER", "VENTAS:CREAR"));
        String precios = usuario("Precios", Set.of("INVENTARIO:VER", "INVENTARIO:PRECIOS"));

        JsonNode p = reservada(PRODUCTOS + "?q=MART-01", cajero, "costo", "margen", "margenPorcentaje")
                .path("contenido").get(0);
        assertThat(p.path("codigo").asText()).isEqualTo("MART-01");
        assertThat(p.path("nombre").asText()).isEqualTo("Producto MART-01");
        assertThat(d(p.path("precio"))).isEqualByComparingTo("25");
        reservada(PRODUCTOS + "/" + id, cajero, "costo", "margen");

        JsonNode sinAviso = reservada(PRODUCTOS + "/" + bajo, cajero, "MARGEN_NEGATIVO");
        assertThat(d(sinAviso.path("precio"))).isEqualByComparingTo("15");
        assertThat(sinAviso.has("advertencias")).isFalse();

        JsonNode dePrecios = exigir(get_(PRODUCTOS + "/" + id, precios), 200);
        assertThat(d(dePrecios.path("costo"))).isEqualByComparingTo("18");
        assertThat(d(dePrecios.path("margen"))).isEqualByComparingTo("7");
        assertThat(costos(exigir(get_(PRODUCTOS + "/" + bajo, precios), 200))).contains("MARGEN_NEGATIVO");
    }

    @Test
    void soloConElPermisoDeCostosTambienSeVeLaFicha() {
        String id = crear("MART-01", 18, 25);
        String conta = usuario("Conta", Set.of("INVENTARIO:VER", "INVENTARIO:COSTOS"));
        assertThat(d(exigir(get_(PRODUCTOS + "/" + id, conta), 200).path("costo"))).isEqualByComparingTo("18");
    }

    @Test
    void editarUnProductoOUnModeloSinVerElCostoLoConserva() {
        String luis = operaSinCostos("Luis");
        String id = crear("MART-01", 18, 25);
        sinCostos(post_(PRODUCTOS, luis, ficha("NUEVO")), 201);
        sinCostos(put_(PRODUCTOS + "/" + id, luis, ficha("MART-01", "descripcion", "De acero")), 200);
        sinCostos(patch_(PRODUCTOS + "/" + id + "/estado", luis, Map.of("activo", false)), 200);
        assertThat(d(exigir(get_(PRODUCTOS + "/" + id, e.token()), 200).path("costo"))).isEqualByComparingTo("18");

        Map<String, Object> polo = ficha("POLO-BAS", "costo", 22, "precio", 40, "atributos", List.of("TALLA"));
        String m = exigir(post_(MODELOS, e.token(), polo), 201).path("id").asText();
        JsonNode generadas = sinCostos(post_(MODELOS + "/" + m + "/variantes/generacion", luis,
                Map.of("valores", Map.of("TALLA", List.of("S", "M")))), 200);
        assertThat(generadas.path("creadas")).hasSize(2);
        assertThat(reservada(MODELOS + "/" + m, luis, "costo", "margen").path("variantes")).hasSize(2);
        reservada(MODELOS, luis, "costo");
        sinCostos(put_(MODELOS + "/" + m, luis, ficha("POLO-BAS", "descripcion", "Algodón", "atributos",
                List.of("TALLA"))), 200);
        sinCostos(patch_(MODELOS + "/" + m + "/estado", luis, Map.of("activo", true)), 200);
        sinCostos(post_(MODELOS, luis, ficha("GORRA", "atributos", List.of("TALLA"))), 201);
        JsonNode mod = exigir(get_(MODELOS + "/" + m, e.token()), 200);
        assertThat(d(mod.path("costo"))).isEqualByComparingTo("22");
        assertThat(d(mod.path("variantes").get(0).path("costo"))).isEqualByComparingTo("22");
    }

    // ---------- Movimientos ----------

    @Test
    void elAlmaceneroAnotaLoQueCostoYNoLoVuelveAVer() {
        String luis = usuario("Luis", Set.of("INVENTARIO:VER", "INVENTARIO:INGRESAR"));
        String id = crear("MART-01", 10, 25);
        ingreso(id, "COMPRA", 10, 10);

        JsonNode mov = sinCostos(conClave(luis, "ingreso-1", entrada(id, 10, 20)), 201);
        assertThat(d(mov.path("lineas").get(0).path("cantidad"))).isEqualByComparingTo("10");
        assertThat(d(mov.path("lineas").get(0).path("saldo"))).isEqualByComparingTo("20");
        JsonNode repetido = sinCostos(conClave(luis, "ingreso-1", entrada(id, 10, 20)), 200);
        assertThat(repetido.path("id").asText()).isEqualTo(mov.path("id").asText());

        reservada(INVENTARIO + "/movimientos/" + mov.path("id").asText(), luis, "costoUnitario", "costoPromedio");
        JsonNode linea = exigir(get_(INVENTARIO + "/movimientos/" + mov.path("id").asText(), e.token()), 200)
                .path("lineas").get(0);
        assertThat(d(linea.path("costoUnitario"))).isEqualByComparingTo("20");
        assertThat(d(linea.path("costoPromedio"))).isEqualByComparingTo("15");
        assertThat(d(exigir(get_(PRODUCTOS + "/" + id, e.token()), 200).path("costo"))).isEqualByComparingTo("15");

        Respuesta mal = post_(INVENTARIO + "/ingresos", luis, entrada(id, 1, -1));
        assertThat(mal.estado()).isEqualTo(422);
        assertThat(mal.cuerpo().toString()).contains("costoUnitario");
        assertThat(exigir(get_(INVENTARIO + "/productos/" + id + "/kardex", luis), 200)).hasSize(2);
    }

    @Test
    void elKardexReservaElCostoTambienAQuienPonePrecios() {
        String luis = usuario("Luis", Set.of("INVENTARIO:VER"));
        String precios = usuario("Precios", Set.of("INVENTARIO:VER", "INVENTARIO:PRECIOS"));
        String id = crear("MART-01", 20, 25);
        ingreso(id, "COMPRA", 10, 20);
        for (String token : List.of(luis, precios)) {
            JsonNode k = reservada(INVENTARIO + "/productos/" + id + "/kardex", token, "costoUnitario",
                    "costoPromedio").get(0);
            assertThat(d(k.path("cantidad"))).isEqualByComparingTo("10");
            assertThat(d(k.path("saldo"))).isEqualByComparingTo("10");
        }
    }

    @Test
    void ningunaOperacionDevuelveElCosto() {
        String luis = operaSinCostos("Luis");
        String id = crear("MART-01", 10, 25);
        String deposito = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "DEP", "nombre", "Depósito",
                "tipo", "SECUNDARIO", "sedeId", sedeCentral())), 201).path("id").asText();

        sinCostos(post_(INVENTARIO + "/ingresos/masivo", luis, Map.of("almacenId", tienda, "motivo", "COMPRA",
                "lineas", List.of(Map.of("codigo", "MART-01", "cantidad", 10, "costoUnitario", 20)))), 201);
        MockMultipartFile csv = new MockMultipartFile("archivo", "c.csv", "text/csv",
                "codigo,cantidad,costo\nMART-01,5,20\n".getBytes(StandardCharsets.UTF_8));
        sinCostos(ejecutar(multipart(INVENTARIO + "/ingresos/csv").file(csv).param("almacenId", tienda), luis, null), 201);
        String salida = sinCostos(post_(INVENTARIO + "/salidas", luis, Map.of("almacenId", tienda, "motivo", "MERMA",
                "lineas", List.of(Map.of("productoId", id, "cantidad", 1)))), 201).path("id").asText();
        sinCostos(post_(INVENTARIO + "/movimientos/" + salida + "/reversion", luis, Map.of()), 201);
        sinCostos(post_(INVENTARIO + "/transferencias", luis, Map.of("origenAlmacenId", tienda, "destinoAlmacenId",
                deposito, "lineas", List.of(Map.of("productoId", id, "cantidad", 2)))), 201);
        sinCostos(post_(INVENTARIO + "/ajustes", luis, Map.of("almacenId", tienda, "motivo", "CONTEO", "conteos",
                List.of(Map.of("productoId", id, "cantidadContada", 12)))), 201);
        for (String consulta : List.of("/stock", "/disponibilidad", "/kardex")) {
            sinCostos(get_(INVENTARIO + "/productos/" + id + consulta, luis), 200);
        }
        sinCostos(get_(INVENTARIO + "/bajo-minimo", luis), 200);
    }

    // ---------- Traslados ----------

    @Test
    void losTrasladosLleganConCantidadesYSinDinero() {
        String norte = sedeNorte();
        String encargada = operaSinCostos("Eva");
        String conta = usuario("Conta", Set.of("INVENTARIO:VER", "INVENTARIO:COSTOS", "CONFIGURACION:TODAS_LAS_SEDES"));
        String id = crear("MART-01", 20, 25);
        ingreso(id, "COMPRA", 50, 20);
        Map<String, Object> envio = Map.of("almacenOrigenId", tienda, "sedeDestinoId", norte, "lineas",
                List.of(Map.of("productoId", id, "cantidad", 10)));

        JsonNode t = sinCostos(post_(INVENTARIO + "/traslados", encargada, envio), 201);
        String url = INVENTARIO + "/traslados/" + t.path("id").asText();
        JsonNode l = sinCostos(post_(url + "/recepcion", encargada, Map.of("lineas", List.of(Map.of("lineaId",
                t.path("lineas").get(0).path("id").asText(), "cantidadRecibida", 8, "motivoDiferencia",
                "DANADO")))), 200).path("lineas").get(0);
        assertThat(d(l.path("cantidadEnviada"))).isEqualByComparingTo("10");
        assertThat(d(l.path("cantidadRecibida"))).isEqualByComparingTo("8");
        assertThat(d(l.path("diferencia"))).isEqualByComparingTo("2");
        assertThat(l.path("motivoDiferencia").asText()).isEqualTo("DANADO");

        reservada(url, encargada, "costoUnitario", "costoDiferencia");
        reservada(INVENTARIO + "/traslados", encargada, "costoUnitario", "costoDiferencia");
        JsonNode perdida = reservada(INVENTARIO + "/traslados/perdidas", encargada, "costoUnitario", "costoTotal").get(0);
        assertThat(d(perdida.path("cantidad"))).isEqualByComparingTo("2");
        JsonNode valorizada = exigir(get_(INVENTARIO + "/traslados/perdidas", conta), 200).get(0);
        assertThat(d(valorizada.path("costoUnitario"))).isEqualByComparingTo("20");
        assertThat(d(valorizada.path("costoTotal"))).isEqualByComparingTo("40");

        String otro = sinCostos(post_(INVENTARIO + "/traslados", encargada, envio), 201).path("id").asText();
        sinCostos(post_(INVENTARIO + "/traslados/" + otro + "/anulacion", encargada, Map.of("motivo", "Error")), 200);
    }
}
