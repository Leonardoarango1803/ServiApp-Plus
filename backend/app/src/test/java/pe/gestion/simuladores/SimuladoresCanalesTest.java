package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio promociones-por-canal, tarea 4.1: simulación por canal, con cupo y máximo por pedido, simulación de una
 * campaña y su escenario comparado con lo real.
 */
class SimuladoresCanalesTest extends PruebaSimuladores {

    private static final String ESCENARIOS = SIMULADORES + "/escenarios";
    private final LocalDate hoy = Fechas.hoy();

    private String dia(int n) {
        return hoy.plusDays(n).toString();
    }

    private void canal(String ventaId, String canal) {
        sql(baseDe(e.id()), "UPDATE venta SET canal = '" + canal + "' WHERE id = '" + ventaId + "'");
    }

    private Map<String, Object> veintePorWhatsapp(String polo, Object... extra) {
        Map<String, Object> campos = new HashMap<>(Map.of("porcentaje", 20, "productos", List.of(polo),
                "canales", List.of("WHATSAPP")));
        for (int i = 0; i < extra.length; i += 2) campos.put((String) extra[i], extra[i + 1]);
        Map<String, Object> p = promocion("Polo 20 WhatsApp", "DESCUENTO", campos);
        p.put("desde", dia(1));
        p.put("hasta", dia(7));
        return p;
    }

    private JsonNode simular(Map<String, Object> promocion) {
        return simularPromocion(Map.of("promocion", promocion, "aumento", 0));
    }

    @Test
    void simulacionPorCanalConCupoYMaximo() {
        configurar(null, 7);
        String polo = producto("POLO", 22, 40, null, 200);
        // Período base: 7 polos por WhatsApp (1 por día, en una línea) y 21 en el mostrador (3 por día).
        canal(vendido(polo, 7, 280, hoy.minusDays(3)), "WHATSAPP");
        vendido(polo, 21, 840, hoy.minusDays(3));

        JsonNode s = simular(veintePorWhatsapp(polo));
        assertThat(s.path("canales").get(0).asText()).isEqualTo("WHATSAPP");
        assertThat(s.path("canales")).hasSize(1);
        JsonNode p = s.path("productos").get(0);
        // Parte de 1 por día: las del mostrador no cuentan.
        assertThat(p.path("sinPromocion").path("unidades").decimalValue()).isEqualByComparingTo("7");
        assertThat(p.path("conPromocion").path("descuento").decimalValue()).isEqualByComparingTo("56.00");
        assertThat(s.path("porCanal").has("MOSTRADOR")).isFalse();
        assertThat(s.path("porCanal").path("WHATSAPP").path("conPromocion").path("unidades").decimalValue())
                .isEqualByComparingTo("7");
        assertThat(s.has("cupo")).isFalse();

        // Cupo de 5: solo 5 llevan el descuento y se agota el quinto día.
        JsonNode conCupo = simular(veintePorWhatsapp(polo, "cupo", 5));
        JsonNode cupo = conCupo.path("cupo");
        assertThat(cupo.path("agotado").asBoolean()).isTrue();
        assertThat(cupo.path("unidadesConOferta").decimalValue()).isEqualByComparingTo("5");
        assertThat(cupo.path("diaAgotamiento").asInt()).isEqualTo(5);
        assertThat(cupo.path("fechaAgotamiento").asText()).isEqualTo(dia(5));
        assertThat(conCupo.path("total").path("conPromocion").path("descuento").decimalValue())
                .isEqualByComparingTo("40.00");
        assertThat(conCupo.path("porCanal").path("WHATSAPP").path("conPromocion").path("descuento").decimalValue())
                .isEqualByComparingTo("40.00");

        // Máximo 2 por pedido: la línea de 7 lleva descuento en solo 2 unidades.
        JsonNode conMaximo = simular(veintePorWhatsapp(polo, "maxPorPedido", 2));
        assertThat(conMaximo.path("total").path("conPromocion").path("descuento").decimalValue())
                .isEqualByComparingTo("16.00");

        // Sin canales, todas las ventas cuentan, por canal.
        Map<String, Object> todos = veintePorWhatsapp(polo);
        todos.remove("canales");
        JsonNode todas = simular(todos);
        assertThat(todas.path("productos").get(0).path("sinPromocion").path("unidades").decimalValue())
                .isEqualByComparingTo("28");
        assertThat(todas.path("canales")).isEmpty();
        assertThat(todas.path("porCanal").path("MOSTRADOR").path("conPromocion").path("unidades").decimalValue())
                .isEqualByComparingTo("21");
    }

    @Test
    void promocionDesdeElEscenarioConservaCanalesYCupo() {
        String polo = producto("POLO", 22, 40, null, 200);
        String id = exigir(post_(ESCENARIOS, e.token(), Map.of("nombre", "Polo por WhatsApp", "tipo", "PROMOCION",
                "simulacion", Map.of("promocion", veintePorWhatsapp(polo, "cupo", 5, "maxPorPedido", 2)))), 201)
                .path("id").asText();
        String promocion = exigir(post_(ESCENARIOS + "/" + id + "/promocion", e.token(), Map.of()), 200)
                .path("promocionId").asText();
        JsonNode p = exigir(get_(PROMOCIONES + "/" + promocion, e.token()), 200);
        assertThat(p.path("canales").toString()).isEqualTo("[\"WHATSAPP\"]");
        assertThat(p.path("cupo").decimalValue()).isEqualByComparingTo("5");
        assertThat(p.path("maxPorPedido").decimalValue()).isEqualByComparingTo("2");
    }

    @Test
    void simulacionDeCampanaYComparacionConLoReal() {
        String polo = producto("POLO", 22, 40, null, 200);
        String tarjeta = producto("TARJETA", 2, 5, null, 200);
        // Período base (del día -10 al -4): polos 7 por WhatsApp y 14 en el mostrador; 21 tarjetas en el mostrador.
        canal(vendido(polo, 7, 280, hoy.minusDays(5)), "WHATSAPP");
        vendido(polo, 14, 560, hoy.minusDays(5));
        vendido(tarjeta, 21, 105, hoy.minusDays(5));

        String regalos = crearPromocion("Regalos", "DESCUENTO", Map.of("porcentaje", 15, "productos", List.of(polo),
                "desde", dia(-2), "hasta", dia(4)));
        String tarjetas = crearPromocion("Tarjetas", "NXM", Map.of("lleva", 3, "paga", 2,
                "productos", List.of(tarjeta), "desde", dia(-2), "hasta", dia(4)));
        String relampago = crearPromocion("Relámpago", "DESCUENTO", Map.of("porcentaje", 25,
                "productos", List.of(polo), "canales", List.of("WHATSAPP"), "desde", dia(-2), "hasta", dia(4)));
        String campana = exigir(post_("/api/v1/campanas", e.token(), Map.of("codigo", "DIA-MADRE",
                "nombre", "Día de la Madre", "desde", dia(-2), "hasta", dia(4),
                "promociones", List.of(regalos, tarjetas, relampago))), 201).path("id").asText();

        Map<String, Object> solicitud = Map.of("campanaId", campana, "baseDesde", dia(-10), "baseHasta", dia(-4),
                "aumento", 0);
        JsonNode s = exigir(post_(SIMULADORES + "/simulacion-campana", e.token(), solicitud), 200);
        assertThat(s.path("campana").path("codigo").asText()).isEqualTo("DIA-MADRE");
        assertThat(s.path("diasBase").asInt()).isEqualTo(7);
        assertThat(s.path("diasCampana").asInt()).isEqualTo(7);
        JsonNode r = s.path("resultado");
        Map<String, JsonNode> porPromocion = new HashMap<>();
        r.path("promociones").forEach(p -> porPromocion.put(p.path("nombre").asText(), p.path("conPromocion")));
        assertThat(porPromocion.get("Regalos").path("descuento").decimalValue()).isEqualByComparingTo("84.00");
        assertThat(porPromocion.get("Relámpago").path("descuento").decimalValue()).isEqualByComparingTo("70.00");
        assertThat(porPromocion.get("Tarjetas").path("descuento").decimalValue()).isEqualByComparingTo("35.00");
        assertThat(r.path("conPromociones").path("unidades").decimalValue()).isEqualByComparingTo("42");
        assertThat(r.path("conPromociones").path("descuento").decimalValue()).isEqualByComparingTo("189.00");
        assertThat(r.path("conPromociones").path("margen").decimalValue()).isEqualByComparingTo("252.00");
        assertThat(r.path("porCanal").path("WHATSAPP").path("unidades").decimalValue()).isEqualByComparingTo("7");
        assertThat(r.path("porCanal").path("MOSTRADOR").path("unidades").decimalValue()).isEqualByComparingTo("35");
        assertThat(post_(SIMULADORES + "/simulacion-campana", e.token(), Map.of()).estado()).isEqualTo(400);

        // Escenario de campaña.
        JsonNode escenario = exigir(post_(ESCENARIOS, e.token(), Map.of("nombre", "Día de la Madre",
                "tipo", "CAMPANA", "simulacion", solicitud)), 201);
        String id = escenario.path("id").asText();
        assertThat(escenario.path("campanaId").asText()).isEqualTo(campana);
        assertThat(escenario.path("resultado").path("resultado").path("conPromociones").path("descuento")
                .decimalValue()).isEqualByComparingTo("189.00");

        // Lo real en 3 de los 7 días: 4 polos por WhatsApp con la relámpago y 6 en el mostrador con Regalos.
        String w = vendido(polo, 4, 136, hoy.minusDays(1));
        canal(w, "WHATSAPP");
        sql(baseDe(e.id()), "UPDATE venta_linea SET promocion_id = '" + relampago + "' WHERE venta_id = '" + w + "'");
        vendido(polo, 6, 204, null);

        JsonNode c = exigir(get_(ESCENARIOS + "/" + id + "/comparacion", e.token()), 200);
        assertThat(c.path("diasTranscurridos").asInt()).isEqualTo(3);
        assertThat(c.path("diasTotales").asInt()).isEqualTo(7);
        assertThat(c.path("parcial").asBoolean()).isTrue();
        JsonNode total = c.path("total").path("unidades");
        assertThat(total.path("estimado").decimalValue()).isEqualByComparingTo("18");
        assertThat(total.path("real").decimalValue()).isEqualByComparingTo("10");
        assertThat(total.path("desviacion").decimalValue()).isEqualByComparingTo("-44.44");
        Map<String, JsonNode> canales = new HashMap<>();
        c.path("canales").forEach(g -> canales.put(g.path("clave").asText(), g.path("unidades")));
        assertThat(canales.get("WHATSAPP").path("estimado").decimalValue()).isEqualByComparingTo("3");
        assertThat(canales.get("WHATSAPP").path("real").decimalValue()).isEqualByComparingTo("4");
        assertThat(canales.get("WHATSAPP").path("desviacion").decimalValue()).isEqualByComparingTo("33.33");
        assertThat(canales.get("MOSTRADOR").path("real").decimalValue()).isEqualByComparingTo("6");
        Map<String, JsonNode> promociones = new HashMap<>();
        c.path("promociones").forEach(g -> promociones.put(g.path("nombre").asText(), g.path("unidades")));
        assertThat(promociones.get("Relámpago").path("real").decimalValue()).isEqualByComparingTo("4");
        assertThat(promociones.get("Regalos").path("estimado").decimalValue()).isEqualByComparingTo("6");
        assertThat(promociones.get("Regalos").path("desviacion").decimalValue()).isEqualByComparingTo("0");
        assertThat(promociones.get("Tarjetas").path("desviacion").decimalValue()).isEqualByComparingTo("-100");

        // Exportación del escenario y de la comparación.
        Descarga tabla = descargar(ESCENARIOS + "/" + id + "?formato=csv");
        assertThat(tabla.estado()).isEqualTo(200);
        assertThat(tabla.texto()).contains("Promoción").contains("Relámpago").contains("WHATSAPP");
        Descarga comparacion = descargar(ESCENARIOS + "/" + id + "/comparacion?formato=csv");
        assertThat(comparacion.estado()).isEqualTo(200);
        assertThat(comparacion.texto()).contains("Canal").contains("Tarjetas");
    }

    /** Cambio margen-de-campana-sin-costo. */
    @Test
    void comparacionDeUnaCampanaConUnProductoSinCosto() {
        String polo = producto("POLO", 22, 40, null, 200);
        String bolsa = producto("BOLSA", 0, 5, null, 200);
        canal(vendido(polo, 7, 280, hoy.minusDays(5)), "WHATSAPP");
        vendido(bolsa, 7, 35, hoy.minusDays(5));
        String todo = crearPromocion("Todo", "DESCUENTO", Map.of("porcentaje", 10, "productos", List.of(polo, bolsa),
                "desde", dia(-2), "hasta", dia(4)));
        String campana = exigir(post_("/api/v1/campanas", e.token(), Map.of("codigo", "SIN-COSTO", "nombre",
                "Sin costo", "desde", dia(-2), "hasta", dia(4), "promociones", List.of(todo))), 201).path("id").asText();
        JsonNode escenario = exigir(post_(ESCENARIOS, e.token(), Map.of("nombre", "Sin costo", "tipo", "CAMPANA",
                "simulacion", Map.of("campanaId", campana, "baseDesde", dia(-10), "baseHasta", dia(-4),
                        "aumento", 0))), 201);
        JsonNode r = escenario.path("resultado").path("resultado");
        // 7 polos a 36 menos 22 de costo.
        assertThat(r.path("conPromociones").path("margen").decimalValue()).isEqualByComparingTo("98.00");
        r.path("productos").forEach(p -> assertThat(p.path("sinCosto").asBoolean())
                .isEqualTo("BOLSA".equals(p.path("codigo").asText())));

        vendido(polo, 2, 72, null);
        vendido(bolsa, 1, 4.5, null);
        String id = escenario.path("id").asText();
        margenVacio(id);
        // Un escenario guardado antes del cambio no trae sinCosto: se abre y se compara igual.
        sql(baseDe(e.id()), "UPDATE escenario_simulacion SET resultado = "
                + "resultado #- '{resultado,productos,0,sinCosto}' #- '{resultado,productos,1,sinCosto}' WHERE id = '"
                + id + "'");
        exigir(get_(ESCENARIOS + "/" + id, e.token()), 200);
        margenVacio(id);
    }

    /** Un producto con costo y sin ventas en el período base no deja sin margen a la campaña. */
    @Test
    void comparacionConUnProductoSinVentasEnElPeriodoBase() {
        String polo = producto("POLO", 22, 40, null, 200);
        String gorra = producto("GORRA", 10, 30, null, 200);
        vendido(polo, 7, 280, hoy.minusDays(5));
        String todo = crearPromocion("Todo", "DESCUENTO", Map.of("porcentaje", 10, "productos", List.of(polo, gorra),
                "desde", dia(-2), "hasta", dia(4)));
        String campana = exigir(post_("/api/v1/campanas", e.token(), Map.of("codigo", "NUEVA", "nombre", "Nueva",
                "desde", dia(-2), "hasta", dia(4), "promociones", List.of(todo))), 201).path("id").asText();
        String id = exigir(post_(ESCENARIOS, e.token(), Map.of("nombre", "Nueva", "tipo", "CAMPANA", "simulacion",
                Map.of("campanaId", campana, "baseDesde", dia(-10), "baseHasta", dia(-4), "aumento", 0))), 201)
                .path("id").asText();
        vendido(gorra, 1, 27, null);
        JsonNode c = exigir(get_(ESCENARIOS + "/" + id + "/comparacion", e.token()), 200);
        // 3 de 7 días de 98.00; lo real, una gorra a 27 con costo 10.
        for (JsonNode f : List.of(c.path("total"), c.path("canales").get(0), c.path("promociones").get(0))) {
            assertThat(f.path("margen").path("estimado").decimalValue()).isEqualByComparingTo("42.00");
            assertThat(f.path("margen").path("real").decimalValue()).isEqualByComparingTo("17.00");
        }
    }

    private void margenVacio(String id) {
        JsonNode c = exigir(get_(ESCENARIOS + "/" + id + "/comparacion", e.token()), 200);
        assertThat(c.path("total").path("unidades").path("real").decimalValue()).isEqualByComparingTo("3");
        assertThat(c.path("canales").size()).isPositive();
        assertThat(c.path("promociones")).hasSize(1);
        java.util.stream.Stream.of(List.of(c.path("total")), c.path("canales"), c.path("promociones"))
                .flatMap(x -> java.util.stream.StreamSupport.stream(x.spliterator(), false)).forEach(f -> {
                    assertThat(f.path("margen").path("estimado").isNumber()).as(f.toString()).isFalse();
                    assertThat(f.path("margen").path("real").isNumber()).as(f.toString()).isFalse();
                });
        for (JsonNode p : c.path("productos")) {
            boolean conCosto = "POLO".equals(p.path("codigo").asText());
            assertThat(p.path("margen").path("estimado").isNumber()).isEqualTo(conCosto);
            assertThat(p.path("margen").path("real").isNumber()).isEqualTo(conCosto);
        }
    }
}
