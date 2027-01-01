package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Cambio simuladores, grupo 4: escenarios guardados, promoción desde el escenario, comparación y exportación. */
class EscenariosTest extends PruebaSimuladores {

    private static final String ESCENARIOS = SIMULADORES + "/escenarios";
    private final LocalDate hoy = Fechas.hoy();

    private Map<String, Object> simulacionPromocion(List<String> productos, int desde, int hasta, Object aumento) {
        Map<String, Object> p = promocion("Polos 15", "DESCUENTO", Map.of("porcentaje", 15, "productos", productos));
        p.put("desde", hoy.plusDays(desde).toString());
        p.put("hasta", hoy.plusDays(hasta).toString());
        Map<String, Object> s = new HashMap<>(Map.of("promocion", p));
        if (aumento != null) s.put("aumento", aumento);
        return s;
    }

    private JsonNode guardar(String nombre, String tipo, Map<String, Object> simulacion) {
        return exigir(post_(ESCENARIOS, e.token(), Map.of("nombre", nombre, "tipo", tipo, "simulacion", simulacion)),
                201);
    }

    @Test
    void guardarConsultarYEliminar() {
        String polo = producto("POLO", 22, 40, null, 100);
        vendido(polo, 56, 2240, hoy.minusDays(1));
        JsonNode g = guardar("Polos 15 % Fiestas Patrias", "PROMOCION", simulacionPromocion(List.of(polo), 1, 10, 60));
        String id = g.path("id").asText();
        assertThat(g.path("tipo").asText()).isEqualTo("PROMOCION");
        assertThat(g.path("datos").path("aumento").decimalValue()).isEqualByComparingTo("60");
        JsonNode con = g.path("resultado").path("productos").get(0).path("conPromocion");
        assertThat(con.path("unidades").decimalValue()).isEqualByComparingTo("32");
        assertThat(con.path("margen").decimalValue()).isEqualByComparingTo("384.00");
        assertThat(g.hasNonNull("creadoPor")).isTrue();
        assertThat(g.hasNonNull("creadoEn")).isTrue();

        // El resultado queda congelado aunque suba el costo.
        ingreso(polo, "COMPRA", 100, 40);
        JsonNode consultado = exigir(get_(ESCENARIOS + "/" + id, e.token()), 200);
        assertThat(consultado.path("resultado").path("productos").get(0).path("conPromocion").path("margen")
                .decimalValue()).isEqualByComparingTo("384.00");
        assertThat(simularPromocion(simulacionPromocion(List.of(polo), 1, 10, 60)).path("productos").get(0)
                .path("conPromocion").path("margen").decimalValue()).isNotEqualByComparingTo("384.00");

        assertThat(elementos(exigir(get_(ESCENARIOS, e.token()), 200))).extracting(x -> x.path("nombre").asText())
                .containsExactly("Polos 15 % Fiestas Patrias");
        Respuesta sinNombre = post_(ESCENARIOS, e.token(), Map.of("nombre", " ", "tipo", "PROMOCION",
                "simulacion", simulacionPromocion(List.of(polo), 1, 10, null)));
        assertThat(sinNombre.estado()).isEqualTo(400);
        assertThat(sinNombre.cuerpo().toString()).contains("nombre");
        assertThat(post_(ESCENARIOS, e.token(), Map.of("nombre", "X", "tipo", "OTRO",
                "simulacion", Map.of())).estado()).isEqualTo(400);

        String analista = usuario("Analista", Set.of("SIMULADORES:VER"));
        assertThat(get_(ESCENARIOS + "/" + id, analista).estado()).isEqualTo(200);
        assertThat(delete_(ESCENARIOS + "/" + id, analista).estado()).isEqualTo(403);
        assertThat(post_(ESCENARIOS, analista, Map.of("nombre", "X", "tipo", "PROMOCION",
                "simulacion", simulacionPromocion(List.of(polo), 1, 10, null))).estado()).isEqualTo(403);
        assertThat(delete_(ESCENARIOS + "/" + id, e.token()).estado()).isEqualTo(204);
        assertThat(get_(ESCENARIOS + "/" + id, e.token()).estado()).isEqualTo(404);
    }

    @Test
    void promocionCreadaDesdeElEscenario() {
        String polo = producto("POLO", 22, 40, null, 100);
        String id = guardar("Polos 15 % Fiestas Patrias", "PROMOCION",
                simulacionPromocion(List.of(polo), 1, 10, null)).path("id").asText();

        String soloSimula = usuario("Simulador", Set.of("SIMULADORES:SIMULAR"));
        assertThat(post_(ESCENARIOS + "/" + id + "/promocion", soloSimula, Map.of()).estado()).isEqualTo(403);

        JsonNode e1 = exigir(post_(ESCENARIOS + "/" + id + "/promocion", e.token(),
                Map.of("nombre", "Fiestas Patrias")), 200);
        String promocionId = e1.path("promocionId").asText();
        JsonNode promo = exigir(get_(PROMOCIONES + "/" + promocionId, e.token()), 200);
        assertThat(promo.path("nombre").asText()).isEqualTo("Fiestas Patrias");
        assertThat(promo.path("porcentaje").decimalValue()).isEqualByComparingTo("15");
        assertThat(promo.path("desde").asText()).isEqualTo(hoy.plusDays(1).toString());
        assertThat(promo.path("hasta").asText()).isEqualTo(hoy.plusDays(10).toString());
        assertThat(elementos(promo.path("productos"))).extracting(JsonNode::asText).containsExactly(polo);
        assertThat(exigir(get_(ESCENARIOS + "/" + id, e.token()), 200).path("promocionId").asText())
                .isEqualTo(promocionId);

        Respuesta segunda = post_(ESCENARIOS + "/" + id + "/promocion", e.token(), Map.of());
        assertThat(segunda.estado()).isEqualTo(409);
        assertThat(segunda.texto("codigo")).isEqualTo("ESCENARIO_CON_PROMOCION");

        String precio = guardar("Subir polo", "PRECIO", Map.of("productoIds", List.of(polo), "precio", 44))
                .path("id").asText();
        assertThat(post_(ESCENARIOS + "/" + precio + "/promocion", e.token(), Map.of()).estado()).isEqualTo(400);
    }

    @Test
    void comparacionDeUnaPromocion() {
        String polo = producto("POLO", 22, 40, null, 200);
        vendido(polo, 56, 2240, hoy.minusDays(10));
        String id = guardar("Campaña", "PROMOCION", simulacionPromocion(List.of(polo), -4, 5, 60)).path("id").asText();
        vendido(polo, 10, 400, hoy.minusDays(2));
        vendido(polo, 8, 320, null);
        String anulada = vendido(polo, 5, 200, hoy.minusDays(1));
        exigir(post_(VENTAS + "/" + anulada + "/anulacion", e.token(), Map.of("motivo", "Prueba")), 200);

        JsonNode c = exigir(get_(ESCENARIOS + "/" + id + "/comparacion", e.token()), 200);
        assertThat(c.path("parcial").asBoolean()).isTrue();
        assertThat(c.path("diasTranscurridos").asInt()).isEqualTo(5);
        assertThat(c.path("diasTotales").asInt()).isEqualTo(10);
        JsonNode u = c.path("productos").get(0).path("unidades");
        assertThat(u.path("estimado").decimalValue()).isEqualByComparingTo("16");
        assertThat(u.path("real").decimalValue()).isEqualByComparingTo("18");
        assertThat(u.path("desviacion").decimalValue()).isEqualByComparingTo("12.50");
        assertThat(c.path("total").path("unidades").path("real").decimalValue()).isEqualByComparingTo("18");
        assertThat(c.path("productos").get(0).path("margen").path("real").decimalValue())
                .isEqualByComparingTo("324.00");

        String futuro = guardar("Futuro", "PROMOCION", simulacionPromocion(List.of(polo), 1, 5, null))
                .path("id").asText();
        Respuesta noIniciado = get_(ESCENARIOS + "/" + futuro + "/comparacion", e.token());
        assertThat(noIniciado.estado()).isEqualTo(422);
        assertThat(noIniciado.texto("codigo")).isEqualTo("ESCENARIO_NO_INICIADO");
    }

    @Test
    void comparacionDeUnCambioDePrecio() {
        String polo = producto("POLO", 22, 40, null, 200);
        vendido(polo, 56, 2240, hoy.minusDays(20));
        String id = guardar("Subir polo", "PRECIO", Map.of("productoIds", List.of(polo), "precio", 44,
                "variacionUnidades", -10, "desde", hoy.minusDays(9).toString())).path("id").asText();
        vendido(polo, 20, 800, hoy.minusDays(5));

        JsonNode c = exigir(get_(ESCENARIOS + "/" + id + "/comparacion", e.token()), 200);
        JsonNode u = c.path("productos").get(0).path("unidades");
        assertThat(c.path("diasTranscurridos").asInt()).isEqualTo(10);
        assertThat(u.path("estimado").decimalValue()).isEqualByComparingTo("18");
        assertThat(u.path("real").decimalValue()).isEqualByComparingTo("20");
        assertThat(u.path("desviacion").decimalValue()).isEqualByComparingTo("11.11");

        String sinFecha = guardar("Sin fecha", "PRECIO", Map.of("productoIds", List.of(polo), "porcentaje", 5))
                .path("id").asText();
        assertThat(get_(ESCENARIOS + "/" + sinFecha + "/comparacion", e.token()).texto("codigo"))
                .isEqualTo("ESCENARIO_NO_INICIADO");
        String manana = guardar("Mañana", "PRECIO", Map.of("productoIds", List.of(polo), "porcentaje", 5,
                "desde", hoy.plusDays(1).toString())).path("id").asText();
        assertThat(get_(ESCENARIOS + "/" + manana + "/comparacion", e.token()).estado()).isEqualTo(422);
    }

    // ---------- Cambio margen-ventas-sin-costo ----------

    /** Gorra que se vende 2 veces sin costo (el día indicado) y luego recibe su costo de 10. */
    private String gorraQueRecibeSuCosto(int diaVenta) {
        String gorra = producto("GORRA", 0, 30, null, 2);
        vendido(gorra, 2, 60, hoy.plusDays(diaVenta));
        ingreso(gorra, "COMPRA", 50, 10);
        return gorra;
    }

    private static JsonNode fila(JsonNode c, String codigo) {
        return elementos(c.path("productos")).stream().filter(f -> f.path("codigo").asText().equals(codigo))
                .findFirst().orElseThrow();
    }

    @Test
    void comparacionDeUnaPromocionConVentasAnterioresAlPrimerCosto() {
        String polo = producto("POLO", 22, 40, null, 200);
        String gorra = gorraQueRecibeSuCosto(-2);
        vendido(polo, 56, 2240, hoy.minusDays(10));
        vendido(gorra, 28, 840, hoy.minusDays(10));
        String id = guardar("Polos y gorras", "PROMOCION", simulacionPromocion(List.of(polo, gorra), -4, 5, 0))
                .path("id").asText();
        vendido(polo, 10, 400, hoy.minusDays(1));
        vendido(gorra, 3, 90, null);

        JsonNode c = exigir(get_(ESCENARIOS + "/" + id + "/comparacion", e.token()), 200);
        JsonNode g = fila(c, "GORRA");
        assertThat(g.path("unidades").path("real").decimalValue()).isEqualByComparingTo("5");
        assertThat(g.path("ventaNeta").path("real").decimalValue()).isEqualByComparingTo("150.00");
        for (JsonNode f : List.of(g, c.path("total"))) {
            assertThat(f.path("margen").path("estimado").isNumber()).as(f.toString()).isTrue();
            assertThat(f.path("margen").path("real").isNumber()).as(f.toString()).isFalse();
            assertThat(f.path("margen").path("desviacion").isNumber()).as(f.toString()).isFalse();
            assertThat(f.path("realSinCosto").asBoolean()).as(f.toString()).isTrue();
        }
        JsonNode p = fila(c, "POLO");
        assertThat(p.path("margen").path("real").decimalValue()).isEqualByComparingTo("180.00");
        assertThat(p.path("margen").path("desviacion").isNumber()).isTrue();
        assertThat(p.path("realSinCosto").asBoolean()).isFalse();

        Descarga csv = descargar(ESCENARIOS + "/" + id + "/comparacion?formato=csv");
        String[] filas = csv.texto().substring(1).split("\r\n");
        assertThat(filas[0]).endsWith(",Real sin costo");
        assertThat(filas).anySatisfy(f -> assertThat(f).startsWith("GORRA,").endsWith(",Sí"));
        assertThat(filas).anySatisfy(f -> assertThat(f).startsWith("POLO,").doesNotEndWith(",Sí"));
        assertThat(filas[filas.length - 1]).startsWith("Total,").endsWith(",Sí");
    }

    @Test
    void comparacionDeUnPrecioConVentasAnterioresAlPrimerCosto() {
        String polo = producto("POLO", 22, 40, null, 200);
        String gorra = gorraQueRecibeSuCosto(-5);
        vendido(polo, 56, 2240, hoy.minusDays(20));
        vendido(gorra, 28, 840, hoy.minusDays(20));
        String id = guardar("Subir", "PRECIO", Map.of("productoIds", List.of(polo, gorra), "porcentaje", 10,
                "desde", hoy.minusDays(9).toString())).path("id").asText();
        vendido(polo, 20, 800, hoy.minusDays(5));
        vendido(gorra, 3, 90, null);

        JsonNode c = exigir(get_(ESCENARIOS + "/" + id + "/comparacion", e.token()), 200);
        JsonNode g = fila(c, "GORRA");
        assertThat(g.path("unidades").path("real").decimalValue()).isEqualByComparingTo("5");
        for (JsonNode f : List.of(g, c.path("total"))) {
            assertThat(f.path("margen").path("estimado").isNumber()).as(f.toString()).isTrue();
            assertThat(f.path("margen").path("real").isNumber()).as(f.toString()).isFalse();
            assertThat(f.path("realSinCosto").asBoolean()).as(f.toString()).isTrue();
        }
        JsonNode p = fila(c, "POLO");
        assertThat(p.path("margen").path("real").decimalValue()).isEqualByComparingTo("360.00");
        assertThat(p.path("realSinCosto").asBoolean()).isFalse();
    }

    @Test
    void exportacionYAcceso() throws Exception {
        String polo = producto("POLO", 22, 40, null, 100);
        String gorra = producto("GORRA", 10, 30, null, 100);
        vendido(polo, 10, 400, hoy.minusDays(3));
        String id = guardar("Dos productos", "PROMOCION", simulacionPromocion(List.of(polo, gorra), -1, 5, 20))
                .path("id").asText();

        Descarga xlsx = descargar(ESCENARIOS + "/" + id + "?formato=xlsx");
        assertThat(xlsx.estado()).isEqualTo(200);
        String hoja = null;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(xlsx.bytes()))) {
            ZipEntry entrada;
            while ((entrada = zip.getNextEntry()) != null) {
                if (entrada.getName().equals("xl/worksheets/sheet1.xml")) {
                    hoja = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        assertThat(hoja).contains("<row r=\"4\">").doesNotContain("<row r=\"5\">").contains(">Total<");

        Descarga csv = descargar(ESCENARIOS + "/" + id + "/comparacion?formato=csv");
        assertThat(csv.estado()).isEqualTo(200);
        String[] filas = csv.texto().substring(1).split("\r\n");
        assertThat(filas).hasSize(4);
        assertThat(filas[0]).startsWith("Código,Producto,Unidades estimado,Unidades real,Unidades desviación %");
        assertThat(filas[3]).startsWith("Total,");
        assertThat(get_(ESCENARIOS + "/" + id + "?formato=pdf", e.token()).estado()).isEqualTo(400);

        String sinPermiso = usuario("Cajero", Set.of("VENTAS:CREAR"));
        assertThat(get_(ESCENARIOS, sinPermiso).estado()).isEqualTo(403);
        desactivarSimuladores();
        assertThat(get_(ESCENARIOS, e.token()).estado()).isEqualTo(403);
    }
}
