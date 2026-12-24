package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.tiendaweb.PruebaTiendaWeb;

/**
 * Cambio promociones-por-canal, tarea 5.1: campaña "Día de la Madre" de punta a punta. Oferta relámpago solo por
 * WhatsApp con horario, cupo y máximo por pedido; cupón solo web; simulación y escenario; pedidos por los dos canales
 * y una venta de mostrador; cupo agotado con línea partida y liberado al cancelar; resultados por canal frente al
 * escenario; aviso de una fecha especial sin campaña.
 */
class PromocionesPorCanalExtremoAExtremoTest extends PruebaTiendaWeb {

    private static final String CAMPANAS = "/api/v1/campanas";
    private static final String ESCENARIOS = SIMULADORES + "/escenarios";
    private final LocalDate hoy = Fechas.hoy();

    private String dia(int n) {
        return hoy.plusDays(n).toString();
    }

    private BigDecimal cupoRestante(String promocion) {
        return exigir(get_(PROMOCIONES + "/" + promocion, e.token()), 200).path("cupoRestante").decimalValue();
    }

    private JsonNode calcular(String canal, List<Map<String, Object>> lineas, String cupon) {
        Map<String, Object> c = new HashMap<>(Map.of("canal", canal, "lineas", lineas, "entrega", recojo()));
        if (cupon != null) c.put("cupon", cupon);
        return exigir(publico(post(pub("/calculo-carrito")), ipAzar(), c), 200);
    }

    private String entregar(JsonNode registrado) {
        String id = idPedido(registrado.path("numero").asText());
        exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);
        return exigir(post_(PW + "/" + id + "/entrega", e.token(), null), 200).path("ventaId").asText();
    }

    @Test
    void diaDeLaMadre() {
        String polo = producto("POLO", 20, 40, null, 40);
        String tarjeta = producto("TARJETA", 2, 5, null, 40);
        // Historial del período base (del día -10 al -4): 7 polos por WhatsApp y 14 en el mostrador.
        String porWhatsapp = vendido(polo, 7, 280, hoy.minusDays(5));
        sql(baseDe(e.id()), "UPDATE venta SET canal = 'WHATSAPP' WHERE id = '" + porWhatsapp + "'");
        vendido(polo, 14, 560, hoy.minusDays(5));

        // 1. Campaña con la oferta relámpago (29.90 solo por WhatsApp, de 12:00 a 14:00, cupo 5, máximo 2) y un
        //    cupón solo web.
        String relampago = crearPromocion("Relámpago", "PRECIO_OFERTA", Map.of("precioOferta", 29.90,
                "productos", List.of(polo), "canales", List.of("WHATSAPP"), "horaDesde", "12:00",
                "horaHasta", "14:00", "cupo", 5, "maxPorPedido", 2, "desde", dia(-1), "hasta", dia(5)));
        String web10 = crearCupon("WEB10", "PORCENTAJE", 10, Map.of("canales", List.of("WEB")));
        JsonNode campana = exigir(post_(CAMPANAS, e.token(), Map.of("codigo", "DIA-MADRE-2027",
                "nombre", "Día de la Madre", "desde", dia(-1), "hasta", dia(5),
                "canales", List.of("WHATSAPP", "WEB", "MOSTRADOR"), "destacados", List.of(Map.of("productoId", polo)),
                "promociones", List.of(relampago), "cupones", List.of(web10))), 201);
        String campanaId = campana.path("id").asText();
        assertThat(campana.path("estado").asText()).isEqualTo("ACTIVA");
        tiendaLista(polo);
        publicar(tarjeta);

        // El horario se respeta a la hora real de la prueba; no hay reloj que fijar, así que para el resto se
        // amplía el horario de la oferta al día completo.
        LocalTime ahora = LocalTime.now(Fechas.ZONA);
        boolean enHorario = !ahora.isBefore(LocalTime.NOON) && ahora.isBefore(LocalTime.of(14, 0));
        assertThat(calcular("WHATSAPP", List.of(lineaPedido(polo, 1)), null).path("total").decimalValue())
                .isEqualByComparingTo(enHorario ? "29.90" : "40");
        sql(baseDe(e.id()), "UPDATE promocion SET hora_desde = '00:00', hora_hasta = '23:59:59' WHERE id = '"
                + relampago + "'");
        assertThat(calcular("WHATSAPP", List.of(lineaPedido(polo, 1)), null).path("total").decimalValue())
                .isEqualByComparingTo("29.90");
        assertThat(calcular("WEB", List.of(lineaPedido(polo, 1)), null).path("total").decimalValue())
                .isEqualByComparingTo("40");
        JsonNode pagina = exigir(verPublico("/campanas/DIA-MADRE-2027"), 200);
        assertThat(pagina.path("destacados").get(0).path("id").asText()).isEqualTo(polo);

        // 2. Simulación de la campaña y escenario guardado: por WhatsApp se estiman 7 polos y el cupo de 5 se agota.
        Map<String, Object> solicitud = Map.of("campanaId", campanaId, "baseDesde", dia(-10), "baseHasta", dia(-4),
                "aumento", 0);
        JsonNode simulacion = exigir(post_(SIMULADORES + "/simulacion-campana", e.token(), solicitud), 200);
        JsonNode oferta = simulacion.path("resultado").path("promociones").get(0);
        assertThat(oferta.path("nombre").asText()).isEqualTo("Relámpago");
        assertThat(oferta.path("cupoAgotado").asBoolean()).isTrue();
        assertThat(oferta.path("conPromocion").path("unidades").decimalValue()).isEqualByComparingTo("7");
        assertThat(simulacion.path("resultado").path("porCanal").path("MOSTRADOR").path("unidades").decimalValue())
                .isEqualByComparingTo("14");
        String escenario = exigir(post_(ESCENARIOS, e.token(), Map.of("nombre", "Día de la Madre", "tipo", "CAMPANA",
                "simulacion", solicitud)), 201).path("id").asText();

        // 3. Pedidos por los dos canales y una venta de mostrador.
        JsonNode a = registrarOk(pedido("WHATSAPP", List.of(lineaPedido(polo, 2)), recojo(), 59.80));
        assertThat(cupoRestante(relampago)).isEqualByComparingTo("3");
        JsonNode porCupon = calcular("WHATSAPP", List.of(lineaPedido(polo, 1)), "WEB10");
        assertThat(porCupon.path("cupon").path("motivo").asText()).isEqualTo("CANAL");
        JsonNode b = registrarOk(pedido("WEB", List.of(lineaPedido(polo, 1), lineaPedido(tarjeta, 2)), recojo(), 45,
                "cupon", "WEB10"));
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 40)), 201);
        assertThat(cupoRestante(relampago)).isEqualByComparingTo("3");

        // 4. El cupo se agota con una línea partida; cancelar el primer pedido lo libera.
        JsonNode c = registrarOk(pedido("WHATSAPP", List.of(lineaPedido(polo, 2)), recojo(), 59.80));
        JsonNode d = registrarOk(pedido("WHATSAPP", List.of(lineaPedido(polo, 2)), recojo(), 69.90));
        assertThat(d.path("pedido").path("lineas")).hasSize(2);
        assertThat(cupoRestante(relampago)).isEqualByComparingTo("0");
        assertThat(calcular("WHATSAPP", List.of(lineaPedido(polo, 1)), null).path("total").decimalValue())
                .isEqualByComparingTo("40");
        exigir(post_(PW + "/" + idPedido(a.path("numero").asText()) + "/cancelacion", e.token(),
                Map.of("motivo", "La clienta desistió")), 200);
        assertThat(cupoRestante(relampago)).isEqualByComparingTo("2");
        entregar(b);
        entregar(c);
        String ventaD = entregar(d);
        assertThat(exigir(get_(VENTAS + "/" + ventaD, e.token()), 200).path("canal").asText()).isEqualTo("WHATSAPP");
        assertThat(cupoRestante(relampago)).isEqualByComparingTo("2");

        // 5. Resultados por canal y comparación con el escenario.
        JsonNode resultados = exigir(get_(CAMPANAS + "/" + campanaId + "/resultados", e.token()), 200);
        JsonNode porCanal = resultados.path("porCanal");
        assertThat(porCanal.path("WHATSAPP").path("unidades").decimalValue()).isEqualByComparingTo("4");
        assertThat(porCanal.path("WHATSAPP").path("neto").decimalValue()).isEqualByComparingTo("129.70");
        // Por la página: el polo y las tarjetas con el cupón de la campaña.
        assertThat(porCanal.path("WEB").path("unidades").decimalValue()).isEqualByComparingTo("3");
        assertThat(porCanal.path("WEB").path("neto").decimalValue()).isEqualByComparingTo("45.00");
        assertThat(porCanal.path("MOSTRADOR").path("unidades").decimalValue()).isEqualByComparingTo("1");
        assertThat(resultados.path("total").path("neto").decimalValue()).isEqualByComparingTo("214.70");

        JsonNode comparacion = exigir(get_(ESCENARIOS + "/" + escenario + "/comparacion", e.token()), 200);
        assertThat(comparacion.path("diasTranscurridos").asInt()).isEqualTo(2);
        assertThat(comparacion.path("diasTotales").asInt()).isEqualTo(7);
        JsonNode total = comparacion.path("total").path("unidades");
        assertThat(total.path("estimado").decimalValue()).isEqualByComparingTo("6");
        assertThat(total.path("real").decimalValue()).isEqualByComparingTo("6");
        assertThat(total.path("desviacion").decimalValue()).isEqualByComparingTo("0");
        Map<String, JsonNode> canales = new HashMap<>();
        comparacion.path("canales").forEach(g -> canales.put(g.path("clave").asText(), g.path("unidades")));
        assertThat(canales.get("WHATSAPP").path("estimado").decimalValue()).isEqualByComparingTo("2");
        assertThat(canales.get("WHATSAPP").path("real").decimalValue()).isEqualByComparingTo("4");
        assertThat(canales.get("WHATSAPP").path("desviacion").decimalValue()).isEqualByComparingTo("100");
        assertThat(canales.get("MOSTRADOR").path("desviacion").decimalValue()).isEqualByComparingTo("-75");
        // Sin historial por la página: estimado 0 y sin desviación.
        assertThat(canales.get("WEB").path("real").decimalValue()).isEqualByComparingTo("1");
        assertThat(canales.get("WEB").has("desviacion")).isFalse();
        JsonNode porOferta = comparacion.path("promociones").get(0).path("unidades");
        assertThat(porOferta.path("estimado").decimalValue()).isEqualByComparingTo("2");
        assertThat(porOferta.path("real").decimalValue()).isEqualByComparingTo("3");

        // 6. Aviso de una fecha especial sin campaña.
        LocalDate feria = hoy.plusDays(12);
        exigir(post_("/api/v1/fechas-especiales", e.token(), Map.of("nombre", "Feria escolar",
                "mes", feria.getMonthValue(), "dia", feria.getDayOfMonth(), "anio", feria.getYear())), 201);
        JsonNode avisos = exigir(get_("/api/v1/avisos", e.token()), 200).path("avisos");
        assertThat(avisos.toString()).contains("Feria escolar sin campaña");
    }
}
