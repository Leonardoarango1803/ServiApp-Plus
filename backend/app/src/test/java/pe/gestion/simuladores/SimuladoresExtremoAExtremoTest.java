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
 * Cambio simuladores, tarea 5.1: una tienda revisa su rentabilidad, simula promociones con estimación manual y con
 * historial, simula una subida de precio, lanza la mejor promoción desde su escenario y la compara con lo vendido.
 */
class SimuladoresExtremoAExtremoTest extends PruebaSimuladores {

    private final LocalDate hoy = Fechas.hoy();

    private Map<String, Object> simulacion(String nombre, String tipo, Map<String, Object> campos, int desde,
                                           int hasta, Object aumento, int diasBase) {
        Map<String, Object> p = promocion(nombre, tipo, campos);
        p.put("desde", hoy.plusDays(desde).toString());
        p.put("hasta", hoy.plusDays(hasta).toString());
        Map<String, Object> s = new HashMap<>(Map.of("promocion", p, "baseDesde", hoy.minusDays(diasBase).toString(),
                "baseHasta", hoy.minusDays(1).toString()));
        if (aumento != null) s.put("aumento", aumento);
        return s;
    }

    private static JsonNode primero(JsonNode simulacion) {
        return simulacion.path("productos").get(0);
    }

    @Test
    void tiendaQueSimulaAntesDeLanzar() {
        String ropa = categoria("Ropa", null);
        String polo = producto("POLO", 22, 40, ropa, 300);
        String medias = producto("MEDIAS", "2.50", "4.50", null, 300);

        // Historia: 2 polos por día antes de una campaña pasada, 3 por día durante, y 2 por día en los últimos días.
        vendido(polo, 56, 2240, hoy.minusDays(40));
        vendido(polo, 30, 1200, hoy.minusDays(15));
        vendido(polo, 20, 800, hoy.minusDays(5));
        vendido(medias, 3, "13.50", hoy.minusDays(3));
        vendido(medias, 3, "13.50", hoy.minusDays(2));
        String pasada = crearPromocion("Polos de invierno", "DESCUENTO",
                Map.of("porcentaje", 10, "productos", List.of(polo)));
        sql(baseDe(e.id()), "UPDATE promocion SET desde = DATE '" + hoy.minusDays(20) + "', hasta = DATE '"
                + hoy.minusDays(11) + "' WHERE id = '" + pasada + "'");

        // 1. Rentabilidad del mes y su exportación.
        JsonNode mes = exigir(get_(SIMULADORES + "/rentabilidad?desde=" + hoy.minusDays(29) + "&hasta=" + hoy,
                e.token()), 200);
        assertThat(elementos(mes.path("filas"))).extracting(f -> f.path("codigo").asText())
                .containsExactly("POLO", "MEDIAS");
        assertThat(mes.path("filas").get(0).path("margen").decimalValue()).isEqualByComparingTo("900.00");
        assertThat(mes.path("totales").path("margen").decimalValue()).isEqualByComparingTo("912.00");
        Descarga csv = descargar(SIMULADORES + "/rentabilidad?desde=" + hoy.minusDays(29) + "&hasta=" + hoy
                + "&formato=csv");
        assertThat(csv.estado()).isEqualTo(200);
        assertThat(csv.texto()).contains("POLO", "912.00");

        // 2. Estimación manual: 15 % en polos con +60 % y 3x2 en medias con +50 %.
        JsonNode quince = simularPromocion(simulacion("Polos 15", "DESCUENTO",
                Map.of("porcentaje", 15, "productos", List.of(polo)), 0, 9, 60, 10));
        assertThat(quince.path("origenAumento").asText()).isEqualTo("MANUAL");
        assertThat(primero(quince).path("conPromocion").path("unidades").decimalValue()).isEqualByComparingTo("32");
        assertThat(primero(quince).path("diferenciaMargen").decimalValue()).isEqualByComparingTo("24.00");
        JsonNode tresPorDos = simularPromocion(simulacion("Medias 3x2", "NXM",
                Map.of("lleva", 3, "paga", 2, "productos", List.of(medias)), 0, 13, 50, 3));
        JsonNode m = primero(tresPorDos);
        assertThat(m.path("descuentoPorUnidad").decimalValue()).isEqualByComparingTo("1.50");
        assertThat(m.path("sinPromocion").path("margen").decimalValue()).isEqualByComparingTo("56.00");
        assertThat(m.path("conPromocion").path("margen").decimalValue()).isEqualByComparingTo("21.00");
        assertThat(m.path("aumentoEquilibrio").decimalValue()).isEqualByComparingTo("300.00");

        // 3. Con historial, el aumento sale de la campaña pasada.
        configurar("HISTORIAL", null);
        Map<String, Object> mejor = simulacion("Polos 15", "DESCUENTO",
                Map.of("porcentaje", 15, "productos", List.of(polo)), 0, 9, 60, 10);
        JsonNode aprendida = simularPromocion(mejor);
        assertThat(aprendida.path("origenAumento").asText()).isEqualTo("HISTORIAL");
        assertThat(aprendida.path("aumento").decimalValue()).isEqualByComparingTo("50.00");
        assertThat(elementos(aprendida.path("promocionesUsadas"))).extracting(u -> u.path("nombre").asText())
                .containsExactly("Polos de invierno");
        assertThat(primero(aprendida).path("conPromocion").path("unidades").decimalValue())
                .isEqualByComparingTo("30");
        assertThat(primero(aprendida).path("conPromocion").path("margen").decimalValue())
                .isEqualByComparingTo("360.00");

        // 4. Subir el polo a 44 con 10 % menos de unidades.
        JsonNode subir = exigir(post_(SIMULADORES + "/simulacion-precio", e.token(), Map.of("productoIds", List.of(polo),
                "precio", 44, "variacionUnidades", -10, "baseDesde", hoy.minusDays(10).toString(),
                "baseHasta", hoy.minusDays(1).toString())), 200);
        assertThat(primero(subir).path("margenPeriodoActual").decimalValue()).isEqualByComparingTo("360.00");
        assertThat(primero(subir).path("margenPeriodoNuevo").decimalValue()).isEqualByComparingTo("396.00");

        // 5. Guarda el escenario y lanza la promoción desde él.
        String escenario = exigir(post_(SIMULADORES + "/escenarios", e.token(), Map.of("nombre", "Polos 15 % julio",
                "tipo", "PROMOCION", "simulacion", mejor)), 201).path("id").asText();
        String promocionId = exigir(post_(SIMULADORES + "/escenarios/" + escenario + "/promocion", e.token(),
                Map.of("nombre", "Polos 15 % julio")), 200).path("promocionId").asText();
        assertThat(exigir(get_(PROMOCIONES + "/" + promocionId, e.token()), 200).path("estado").asText())
                .isEqualTo("ACTIVA");

        // 6. Vende durante la campaña (el polo sale con 15 %) y compara.
        JsonNode venta = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 4)), null, 136)), 201);
        assertThat(venta.path("lineas").get(0).path("promocionId").asText()).isEqualTo(promocionId);
        JsonNode c = exigir(get_(SIMULADORES + "/escenarios/" + escenario + "/comparacion", e.token()), 200);
        assertThat(c.path("parcial").asBoolean()).isTrue();
        assertThat(c.path("diasTranscurridos").asInt()).isEqualTo(1);
        JsonNode fila = c.path("productos").get(0);
        assertThat(fila.path("unidades").path("estimado").decimalValue()).isEqualByComparingTo("3");
        assertThat(fila.path("unidades").path("real").decimalValue()).isEqualByComparingTo("4");
        assertThat(fila.path("unidades").path("desviacion").decimalValue()).isEqualByComparingTo("33.33");
        assertThat(fila.path("descuento").path("estimado").decimalValue()).isEqualByComparingTo("18.00");
        assertThat(fila.path("descuento").path("real").decimalValue()).isEqualByComparingTo("24.00");
        assertThat(fila.path("margen").path("estimado").decimalValue()).isEqualByComparingTo("36.00");
        assertThat(fila.path("margen").path("real").decimalValue()).isEqualByComparingTo("48.00");
    }
}
