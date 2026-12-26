package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Cambio simuladores, tareas 3.2 a 3.4: configuración, simulación de promociones y de precios, y acceso. */
class SimuladoresTest extends PruebaSimuladores {

    private final LocalDate hoy = Fechas.hoy();

    private Map<String, Object> promo(String nombre, String tipo, Map<String, Object> campos, int desde, int hasta) {
        Map<String, Object> p = promocion(nombre, tipo, campos);
        p.put("desde", hoy.plusDays(desde).toString());
        p.put("hasta", hoy.plusDays(hasta).toString());
        return p;
    }

    private Map<String, Object> solicitud(Map<String, Object> promocion, Object aumento) {
        Map<String, Object> s = new HashMap<>(Map.of("promocion", promocion));
        if (aumento != null) s.put("aumento", aumento);
        return s;
    }

    private static JsonNode producto(JsonNode simulacion, int i) {
        return simulacion.path("productos").get(i);
    }

    @Test
    void configuracionYPeriodoBase() {
        JsonNode c = exigir(get_(SIMULADORES + "/configuracion", e.token()), 200);
        assertThat(c.path("estimacion").asText()).isEqualTo("MANUAL");
        assertThat(c.path("periodoBaseDias").asInt()).isEqualTo(28);

        String polo = producto("POLO", 22, 40, null, 100);
        Map<String, Object> quince = promo("Polo 15", "DESCUENTO", Map.of("porcentaje", 15, "productos", List.of(polo)),
                1, 10);
        JsonNode s = simularPromocion(solicitud(quince, null));
        assertThat(s.path("baseDesde").asText()).isEqualTo(hoy.minusDays(28).toString());
        assertThat(s.path("baseHasta").asText()).isEqualTo(hoy.minusDays(1).toString());
        assertThat(s.path("diasBase").asInt()).isEqualTo(28);

        JsonNode cambiada = exigir(put_(SIMULADORES + "/configuracion", e.token(),
                Map.of("estimacion", "HISTORIAL", "periodoBaseDias", 56)), 200);
        assertThat(cambiada.path("estimacion").asText()).isEqualTo("HISTORIAL");
        assertThat(simularPromocion(solicitud(quince, null)).path("baseDesde").asText())
                .isEqualTo(hoy.minusDays(56).toString());

        Respuesta magia = put_(SIMULADORES + "/configuracion", e.token(), Map.of("estimacion", "MAGIA"));
        assertThat(magia.estado()).isEqualTo(400);
        assertThat(magia.cuerpo().toString()).contains("estimacion");
        assertThat(put_(SIMULADORES + "/configuracion", e.token(), Map.of("periodoBaseDias", 400)).estado())
                .isEqualTo(400);

        Map<String, Object> invertido = solicitud(quince, null);
        invertido.put("baseDesde", hoy.minusDays(1).toString());
        invertido.put("baseHasta", hoy.minusDays(10).toString());
        Respuesta r = post_(SIMULADORES + "/simulacion-promocion", e.token(), invertido);
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.cuerpo().toString()).contains("baseDesde");
    }

    @Test
    void poloAlQuinceYAumentoManual() {
        String polo = producto("POLO", 22, 40, null, 100);
        vendido(polo, 56, 2240, hoy.minusDays(1));
        Map<String, Object> quince = promo("Polo 15", "DESCUENTO", Map.of("porcentaje", 15, "productos", List.of(polo)),
                1, 10);

        JsonNode s = simularPromocion(solicitud(quince, 60));
        assertThat(s.path("diasPromocion").asInt()).isEqualTo(10);
        assertThat(s.path("origenAumento").asText()).isEqualTo("MANUAL");
        assertThat(s.path("aumento").decimalValue()).isEqualByComparingTo("60");
        JsonNode p = producto(s, 0);
        assertThat(p.path("costo").decimalValue()).isEqualByComparingTo("22");
        assertThat(p.path("sinPromocion").path("unidades").decimalValue()).isEqualByComparingTo("20");
        assertThat(p.path("sinPromocion").path("margen").decimalValue()).isEqualByComparingTo("360.00");
        JsonNode con = p.path("conPromocion");
        assertThat(con.path("unidades").decimalValue()).isEqualByComparingTo("32");
        assertThat(con.path("ventaBruta").decimalValue()).isEqualByComparingTo("1280.00");
        assertThat(con.path("descuento").decimalValue()).isEqualByComparingTo("192.00");
        assertThat(con.path("ventaNeta").decimalValue()).isEqualByComparingTo("1088.00");
        assertThat(con.path("costo").decimalValue()).isEqualByComparingTo("704.00");
        assertThat(con.path("margen").decimalValue()).isEqualByComparingTo("384.00");
        assertThat(p.path("diferenciaMargen").decimalValue()).isEqualByComparingTo("24.00");
        assertThat(p.path("aumentoEquilibrio").decimalValue()).isEqualByComparingTo("50.00");
        assertThat(s.path("total").path("diferenciaMargen").decimalValue()).isEqualByComparingTo("24.00");

        // Sin indicar aumento: 0 % manual.
        JsonNode sinAumento = simularPromocion(solicitud(quince, null));
        assertThat(sinAumento.path("aumento").decimalValue()).isEqualByComparingTo("0");
        assertThat(sinAumento.path("origenAumento").asText()).isEqualTo("MANUAL");
        assertThat(sinAumento.path("sinHistorial").asBoolean()).isFalse();
        assertThat(post_(SIMULADORES + "/simulacion-promocion", e.token(), solicitud(quince, 1200)).estado()).isEqualTo(400);

        // Promoción no válida: el mismo error que al registrarla.
        Map<String, Object> excesiva = promo("Mal", "DESCUENTO", Map.of("porcentaje", 120, "productos", List.of(polo)),
                1, 10);
        Respuesta simulada = post_(SIMULADORES + "/simulacion-promocion", e.token(), solicitud(excesiva, null));
        Respuesta registrada = post_(PROMOCIONES, e.token(), excesiva);
        assertThat(simulada.estado()).isEqualTo(registrada.estado()).isEqualTo(400);
        assertThat(simulada.cuerpo().path("errores").isEmpty()).isFalse();
        assertThat(simulada.cuerpo().path("errores")).isEqualTo(registrada.cuerpo().path("errores"));
    }

    @Test
    void tresPorDosEnJabonYCosto() {
        String jabon = producto("JABON", "2.50", "4.50", null, 100);
        vendido(jabon, 3, "13.50", hoy.minusDays(2));
        vendido(jabon, 3, "13.50", hoy.minusDays(1));
        Map<String, Object> s = solicitud(promo("3x2", "NXM", Map.of("lleva", 3, "paga", 2,
                "productos", List.of(jabon)), 1, 14), 50);
        s.put("baseDesde", hoy.minusDays(2).toString());
        s.put("baseHasta", hoy.minusDays(1).toString());
        JsonNode p = producto(simularPromocion(s), 0);
        assertThat(p.path("descuentoPorUnidad").decimalValue()).isEqualByComparingTo("1.50");
        assertThat(p.path("sinPromocion").path("unidades").decimalValue()).isEqualByComparingTo("42");
        assertThat(p.path("sinPromocion").path("margen").decimalValue()).isEqualByComparingTo("84.00");
        assertThat(p.path("conPromocion").path("unidades").decimalValue()).isEqualByComparingTo("63");
        assertThat(p.path("conPromocion").path("descuento").decimalValue()).isEqualByComparingTo("94.50");
        assertThat(p.path("conPromocion").path("margen").decimalValue()).isEqualByComparingTo("31.50");

        // Producto sin ventas en el período base y sin costo: se marca.
        String nuevo = producto("NUEVO", 0, 10, null, null);
        JsonNode n = producto(simularPromocion(solicitud(promo("Nuevo", "DESCUENTO",
                Map.of("porcentaje", 10, "productos", List.of(nuevo)), 1, 5), null)), 0);
        assertThat(n.path("sinHistorialVentas").asBoolean()).isTrue();
        assertThat(n.path("sinCosto").asBoolean()).isTrue();

        // Último costo de compra.
        String polo = producto("POLO", 22, 40, null, 10);
        ingreso(polo, "COMPRA", 10, 26);
        exigir(put_(PRECIOS + "/margenes", e.token(), Map.of("baseCosto", "ULTIMA_COMPRA", "redondeo", "0.50")), 200);
        JsonNode conUltimo = producto(simularPromocion(solicitud(promo("Polo", "DESCUENTO",
                Map.of("porcentaje", 10, "productos", List.of(polo)), 1, 5), null)), 0);
        assertThat(conUltimo.path("costo").decimalValue()).isEqualByComparingTo("26");
    }

    /** Una promoción pasada de 10 días: 2 por día en los 28 días previos y 3 por día durante. */
    private void promocionPasada(String nombre, String producto) {
        vendido(producto, 56, 56 * 40, hoy.minusDays(30));
        vendido(producto, 30, 30 * 40, hoy.minusDays(15));
        String id = crearPromocion(nombre, "DESCUENTO", Map.of("porcentaje", 10, "productos", List.of(producto)));
        sql(baseDe(e.id()), "UPDATE promocion SET desde = DATE '" + hoy.minusDays(20) + "', hasta = DATE '"
                + hoy.minusDays(11) + "' WHERE id = '" + id + "'");
    }

    @Test
    void aumentoAprendidoDelHistorial() {
        String ropa = categoria("Ropa", null);
        String polo = producto("POLO", 22, 40, ropa, 200);
        String gorra = producto("GORRA", 10, 30, ropa, 50);
        promocionPasada("Polos pasados", polo);
        configurar("HISTORIAL", null);

        JsonNode s = simularPromocion(solicitud(promo("Polos", "DESCUENTO",
                Map.of("porcentaje", 15, "productos", List.of(polo)), 1, 10), 20));
        assertThat(s.path("origenAumento").asText()).isEqualTo("HISTORIAL");
        assertThat(s.path("aumento").decimalValue()).isEqualByComparingTo("50.00");
        assertThat(s.path("nivelAprendizaje").asText()).isEqualTo("PRODUCTO");
        assertThat(elementos(s.path("promocionesUsadas"))).extracting(u -> u.path("nombre").asText())
                .containsExactly("Polos pasados");

        JsonNode deCategoria = simularPromocion(solicitud(promo("Gorras", "DESCUENTO",
                Map.of("porcentaje", 15, "productos", List.of(gorra)), 1, 10), null));
        assertThat(deCategoria.path("aumento").decimalValue()).isEqualByComparingTo("50.00");
        assertThat(deCategoria.path("nivelAprendizaje").asText()).isEqualTo("CATEGORIA");
        assertThat(deCategoria.path("origenAumento").asText()).isEqualTo("HISTORIAL");
    }

    /** Cambio limitar-rangos-y-ejecuciones, revisión de seguridad: una promoción que empezó hace más de 366 días no se aprende. */
    @Test
    void promocionPasadaDeHaceMasDeUnAnioNoSeAprende() {
        String polo = producto("POLO", 22, 40, null, 200);
        vendido(polo, 56, 56 * 40, hoy.minusDays(30));
        vendido(polo, 30, 30 * 40, hoy.minusDays(15));
        String id = crearPromocion("Desde el año 1", "DESCUENTO", Map.of("porcentaje", 10, "productos", List.of(polo)));
        sql(baseDe(e.id()), "UPDATE promocion SET desde = DATE '0001-01-01', hasta = DATE '" + hoy.minusDays(11)
                + "' WHERE id = '" + id + "'");
        configurar("HISTORIAL", null);

        long inicio = System.nanoTime();
        JsonNode s = simularPromocion(solicitud(promo("Polos", "DESCUENTO",
                Map.of("porcentaje", 15, "productos", List.of(polo)), 1, 10), 20));
        assertThat(java.time.Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(java.time.Duration.ofSeconds(5));
        assertThat(s.path("origenAumento").asText()).isEqualTo("MANUAL");
        assertThat(elementos(s.path("promocionesUsadas"))).isEmpty();
    }

    @Test
    void respaldoManualSinHistorial() {
        String polo = producto("POLO", 22, 40, null, 100);
        configurar("HISTORIAL", null);
        JsonNode s = simularPromocion(solicitud(promo("Polos", "DESCUENTO",
                Map.of("porcentaje", 15, "productos", List.of(polo)), 1, 10), 20));
        assertThat(s.path("aumento").decimalValue()).isEqualByComparingTo("20");
        assertThat(s.path("origenAumento").asText()).isEqualTo("MANUAL");
        assertThat(s.path("sinHistorial").asBoolean()).isTrue();
        assertThat(s.hasNonNull("nivelAprendizaje")).isFalse();
    }

    @Test
    void cambioDePrecio() {
        String ropa = categoria("Ropa", null);
        String polo = producto("POLO", 22, 40, ropa, 80);
        vendido(polo, 60, 2400, hoy.minusDays(1));

        Map<String, Object> subir = new HashMap<>(Map.of("productoIds", List.of(polo), "precio", 44,
                "variacionUnidades", -10, "desde", hoy.plusDays(1).toString()));
        JsonNode r = exigir(post_(SIMULADORES + "/simulacion-precio", e.token(), subir), 200);
        assertThat(r.path("desde").asText()).isEqualTo(hoy.plusDays(1).toString());
        JsonNode p = producto(r, 0);
        assertThat(p.path("margenUnitarioActual").decimalValue()).isEqualByComparingTo("18.00");
        assertThat(p.path("margenUnitarioNuevo").decimalValue()).isEqualByComparingTo("22.00");
        assertThat(p.path("margenPeriodoActual").decimalValue()).isEqualByComparingTo("1080.00");
        assertThat(p.path("unidadesNuevas").decimalValue()).isEqualByComparingTo("54");
        assertThat(p.path("margenPeriodoNuevo").decimalValue()).isEqualByComparingTo("1188.00");
        assertThat(p.path("unidadesEquilibrio").decimalValue()).isEqualByComparingTo("49.09");
        assertThat(p.path("variacionEquilibrio").decimalValue()).isEqualByComparingTo("-18.18");
        assertThat(p.path("valorStockActual").decimalValue()).isEqualByComparingTo("800.00");
        assertThat(p.path("valorStockNuevo").decimalValue()).isEqualByComparingTo("880.00");

        JsonNode porCategoria = exigir(post_(SIMULADORES + "/simulacion-precio", e.token(),
                Map.of("categoriaId", ropa, "porcentaje", 10)), 200);
        assertThat(producto(porCategoria, 0).path("precioNuevo").decimalValue()).isEqualByComparingTo("44.00");

        JsonNode bajo = producto(exigir(post_(SIMULADORES + "/simulacion-precio", e.token(),
                Map.of("productoIds", List.of(polo), "precio", 20)), 200), 0);
        assertThat(bajo.path("bajoCosto").asBoolean()).isTrue();
        assertThat(bajo.hasNonNull("unidadesEquilibrio")).isFalse();

        assertThat(post_(SIMULADORES + "/simulacion-precio", e.token(), Map.of("productoIds", List.of(polo), "precio", 44,
                "porcentaje", 10)).estado()).isEqualTo(400);
        assertThat(post_(SIMULADORES + "/simulacion-precio", e.token(), Map.of("precio", 44)).estado()).isEqualTo(400);
    }

    @Test
    void accesoALosSimuladores() {
        String polo = producto("POLO", 22, 40, null, 10);
        Map<String, Object> s = solicitud(promo("P", "DESCUENTO", Map.of("porcentaje", 15, "productos",
                List.of(polo)), 1, 10), null);
        String soloVer = usuario("Analista", Set.of("SIMULADORES:VER"));
        assertThat(post_(SIMULADORES + "/simulacion-promocion", soloVer, s).estado()).isEqualTo(403);
        assertThat(post_(SIMULADORES + "/simulacion-precio", soloVer, Map.of("productoIds", List.of(polo), "precio", 44))
                .estado()).isEqualTo(403);
        assertThat(get_(SIMULADORES + "/configuracion", soloVer).estado()).isEqualTo(403);
        String simulador = usuario("Simulador", Set.of("SIMULADORES:SIMULAR"));
        assertThat(post_(SIMULADORES + "/simulacion-promocion", simulador, s).estado()).isEqualTo(200);
        desactivarSimuladores();
        assertThat(post_(SIMULADORES + "/simulacion-promocion", e.token(), s).estado()).isEqualTo(403);
    }
}
