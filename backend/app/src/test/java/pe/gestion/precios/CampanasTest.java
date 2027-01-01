package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.simuladores.PruebaSimuladores;

/**
 * Cambio promociones-por-canal, tareas 2.1 a 2.4: campañas, vínculo con promociones y cupones, estados, cancelación,
 * calendario de fechas especiales, aviso de fecha sin campaña y resultados por canal frente al período base.
 */
class CampanasTest extends PruebaSimuladores {

    private static final String CAMPANAS = "/api/v1/campanas";
    private static final String FECHAS = "/api/v1/fechas-especiales";

    private static String dias(int n) {
        return Fechas.hoy().plusDays(n).toString();
    }

    private Map<String, Object> campana(String codigo, int desde, int hasta, Object... extra) {
        Map<String, Object> c = new HashMap<>(Map.of("codigo", codigo, "nombre", "Campaña " + codigo,
                "desde", dias(desde), "hasta", dias(hasta)));
        for (int i = 0; i < extra.length; i += 2) c.put((String) extra[i], extra[i + 1]);
        return c;
    }

    private JsonNode crearCampana(Map<String, Object> c) {
        return exigir(post_(CAMPANAS, e.token(), c), 201);
    }

    private List<JsonNode> calendario(String filtros) {
        return elementos(exigir(get_(CAMPANAS + "/calendario" + filtros, e.token()), 200));
    }

    private List<JsonNode> avisosDeFechas() {
        List<JsonNode> r = new ArrayList<>();
        exigir(get_("/api/v1/avisos", e.token()), 200).path("avisos").forEach(a -> {
            if ("FECHA_ESPECIAL".equals(a.path("fuente").asText())) r.add(a);
        });
        return r;
    }

    @Test
    void campanasEstadosYVinculos() {
        String polo = producto("POLO", 20, 40, null, null);
        String regalos = crearPromocion("Regalos 15 %", "DESCUENTO", Map.of("porcentaje", 15,
                "productos", List.of(polo)));
        String cupon = crearCupon("MAMA10", "PORCENTAJE", 10, Map.of());

        assertThat(post_(CAMPANAS, e.token(), campana("X", 1, 5)).estado()).isEqualTo(400);
        assertThat(post_(CAMPANAS, e.token(), campana("AL-REVES", 5, 1)).estado()).isEqualTo(400);
        assertThat(post_(CAMPANAS, e.token(), campana("SIN-NADA", 1, 5, "destacados",
                List.of(Map.of()))).estado()).isEqualTo(400);
        assertThat(post_(CAMPANAS, e.token(), campana("CANAL-RARO", 1, 5, "canales", List.of("TV"))).estado())
                .isEqualTo(400);

        JsonNode madre = crearCampana(campana("dia-madre-2027", 10, 20, "canales", List.of("WHATSAPP", "WEB"),
                "descripcion", "Regalos para mamá", "destacados", List.of(Map.of("productoId", polo)),
                "promociones", List.of(regalos), "cupones", List.of(cupon)));
        assertThat(madre.path("estado").asText()).isEqualTo("PROGRAMADA");
        assertThat(madre.path("codigo").asText()).isEqualTo("dia-madre-2027");
        assertThat(madre.path("promociones").get(0).path("nombre").asText()).isEqualTo("Regalos 15 %");
        assertThat(madre.path("cupones").get(0).path("codigo").asText()).isEqualTo("MAMA10");
        assertThat(madre.path("destacados").get(0).path("productoId").asText()).isEqualTo(polo);
        assertThat(exigir(get_(PROMOCIONES + "/" + regalos, e.token()), 200).path("campanaId").asText())
                .isEqualTo(madre.path("id").asText());
        assertThat(post_(CAMPANAS, e.token(), campana("DIA-MADRE-2027", 1, 5)).estado()).isEqualTo(409);

        // Una promoción a lo sumo en una campaña.
        Respuesta otra = post_(CAMPANAS, e.token(), campana("OTRA", 1, 5, "promociones", List.of(regalos)));
        assertThat(otra.estado()).isEqualTo(409);
        assertThat(otra.codigo()).isEqualTo("PROMOCION_EN_OTRA_CAMPANA");
        Respuesta otroCupon = post_(CAMPANAS, e.token(), campana("OTRA", 1, 5, "cupones", List.of(cupon)));
        assertThat(otroCupon.codigo()).isEqualTo("PROMOCION_EN_OTRA_CAMPANA");

        // Estados derivados y borrador.
        assertThat(crearCampana(campana("ACTIVA", -1, 3)).path("estado").asText()).isEqualTo("ACTIVA");
        assertThat(crearCampana(campana("PASADA", -10, -2)).path("estado").asText()).isEqualTo("FINALIZADA");
        JsonNode borrador = crearCampana(campana("BORRADOR", 1, 3, "borrador", true));
        assertThat(borrador.path("estado").asText()).isEqualTo("BORRADOR");
        JsonNode publicada = exigir(put_(CAMPANAS + "/" + borrador.path("id").asText(), e.token(),
                campana("BORRADOR", 1, 3, "borrador", false)), 200);
        assertThat(publicada.path("estado").asText()).isEqualTo("PROGRAMADA");
        assertThat(elementos(exigir(get_(CAMPANAS + "?estado=FINALIZADA", e.token()), 200))).hasSize(1);

        // Editar sin la promoción la desvincula: queda libre para otra campaña.
        exigir(put_(CAMPANAS + "/" + madre.path("id").asText(), e.token(), campana("DIA-MADRE-2027", 10, 20,
                "cupones", List.of(cupon))), 200);
        assertThat(exigir(get_(PROMOCIONES + "/" + regalos, e.token()), 200).has("campanaId")).isFalse();
        exigir(post_(CAMPANAS, e.token(), campana("OTRA", 1, 5, "promociones", List.of(regalos))), 201);
    }

    @Test
    void cancelarPausaPromocionesYDesactivaCupones() {
        String polo = producto("POLO", 20, 40, null, 10);
        String regalos = crearPromocion("Regalos 15 %", "DESCUENTO", Map.of("porcentaje", 15,
                "productos", List.of(polo)));
        String cupon = crearCupon("MAMA10", "PORCENTAJE", 10, Map.of());
        String id = crearCampana(campana("MADRE", -1, 5, "promociones", List.of(regalos),
                "cupones", List.of(cupon))).path("id").asText();
        JsonNode antes = exigir(post_(VENTAS + "/calculo", e.token(), venta(List.of(linea(polo, 1)), null, null)), 200);
        assertThat(antes.path("total").decimalValue()).isEqualByComparingTo("34");

        JsonNode cancelada = exigir(post_(CAMPANAS + "/" + id + "/cancelacion", e.token(), null), 200);
        assertThat(cancelada.path("estado").asText()).isEqualTo("CANCELADA");
        assertThat(cancelada.path("promociones").get(0).path("estado").asText()).isEqualTo("PAUSADA");
        assertThat(cancelada.path("cupones").get(0).path("activo").asBoolean()).isFalse();
        JsonNode despues = exigir(post_(VENTAS + "/calculo", e.token(), venta(List.of(linea(polo, 1)), "MAMA10",
                null)), 200);
        assertThat(despues.path("total").decimalValue()).isEqualByComparingTo("40");
        assertThat(despues.path("cupon").path("aplicado").asBoolean()).isFalse();

        assertThat(post_(CAMPANAS + "/" + id + "/cancelacion", e.token(), null).estado()).isEqualTo(409);
        Respuesta editar = put_(CAMPANAS + "/" + id, e.token(), campana("MADRE", -1, 5));
        assertThat(editar.codigo()).isEqualTo("CAMPANA_CANCELADA");
        String pasada = crearCampana(campana("PASADA", -10, -2)).path("id").asText();
        Respuesta finalizada = post_(CAMPANAS + "/" + pasada + "/cancelacion", e.token(), null);
        assertThat(finalizada.estado()).isEqualTo(422);
        assertThat(finalizada.codigo()).isEqualTo("CAMPANA_FINALIZADA");
    }

    @Test
    void calendarioConFechasPropiasYOcultas() {
        JsonNode aniversario = exigir(post_(FECHAS, e.token(), Map.of("nombre", "Aniversario Bodega Ángel",
                "mes", 9, "dia", 15)), 201);
        assertThat(aniversario.path("origen").asText()).isEqualTo("EMPRESA");
        assertThat(post_(FECHAS, e.token(), Map.of("nombre", "Imposible", "mes", 2, "dia", 30)).estado())
                .isEqualTo(400);

        String rango = "?desde=" + Fechas.hoy() + "&hasta=" + Fechas.hoy().plusYears(2).minusDays(1);
        List<JsonNode> todas = calendario(rango);
        List<JsonNode> aniversarios = todas.stream()
                .filter(f -> f.path("nombre").asText().equals("Aniversario Bodega Ángel")).toList();
        assertThat(aniversarios).hasSize(2);
        assertThat(aniversarios.get(0).path("conCampana").asBoolean()).isFalse();
        assertThat(LocalDate.parse(aniversarios.get(0).path("fecha").asText()).getDayOfMonth()).isEqualTo(15);
        assertThat(todas.stream().filter(f -> f.path("codigo").asText().equals("DIA_MADRE"))).isNotEmpty();

        // Las fechas de la plataforma se ocultan, pero no se editan.
        JsonNode navidad = elementos(exigir(get_(FECHAS, e.token()), 200)).stream()
                .filter(f -> f.path("codigo").asText().equals("NAVIDAD")).findFirst().orElseThrow();
        String navidadId = navidad.path("id").asText();
        Respuesta editar = put_(FECHAS + "/" + navidadId, e.token(), Map.of("nombre", "X", "mes", 12, "dia", 24));
        assertThat(editar.codigo()).isEqualTo("FECHA_DE_PLATAFORMA");
        exigir(patch_(FECHAS + "/" + navidadId, e.token(), Map.of("oculta", true)), 200);
        assertThat(calendario(rango).stream().filter(f -> f.path("codigo").asText().equals("NAVIDAD"))).isEmpty();
        assertThat(calendario(rango + "&incluirOcultas=true").stream()
                .filter(f -> f.path("codigo").asText().equals("NAVIDAD"))).hasSize(2);

        // Una campaña que cubre la fecha aparece en el calendario.
        LocalDate proxima = LocalDate.parse(aniversarios.get(0).path("fecha").asText());
        crearCampana(campana("ANIVERSARIO", (int) (proxima.toEpochDay() - Fechas.hoy().toEpochDay()) - 2,
                (int) (proxima.toEpochDay() - Fechas.hoy().toEpochDay())));
        JsonNode cubierta = calendario(rango).stream()
                .filter(f -> f.path("nombre").asText().equals("Aniversario Bodega Ángel")).findFirst().orElseThrow();
        assertThat(cubierta.path("conCampana").asBoolean()).isTrue();
        assertThat(cubierta.path("campanas").get(0).path("codigo").asText()).isEqualTo("ANIVERSARIO");

        assertThat(get_(CAMPANAS + "/calendario?desde=" + Fechas.hoy() + "&hasta=" + Fechas.hoy().plusYears(3),
                e.token()).estado()).isEqualTo(400);
        assertThat(delete_(FECHAS + "/" + aniversario.path("id").asText(), e.token()).estado()).isEqualTo(204);
    }

    @Test
    void avisoDeFechaEspecialSinCampana() {
        LocalDate fecha = Fechas.hoy().plusDays(5);
        exigir(post_(FECHAS, e.token(), Map.of("nombre", "Feria del barrio", "mes", fecha.getMonthValue(),
                "dia", fecha.getDayOfMonth(), "anio", fecha.getYear())), 201);
        List<JsonNode> avisos = avisosDeFechas();
        assertThat(avisos).anySatisfy(a -> {
            assertThat(a.path("titulo").asText()).isEqualTo("Feria del barrio sin campaña");
            assertThat(a.path("vencimiento").asText()).isEqualTo(fecha.toString());
        });

        // Con una campaña que la cubre, el aviso se resuelve.
        crearCampana(campana("FERIA", 3, 6));
        assertThat(avisosDeFechas()).noneSatisfy(a ->
                assertThat(a.path("titulo").asText()).isEqualTo("Feria del barrio sin campaña"));

        // Con menos días de anticipación, una fecha más lejana no avisa.
        LocalDate lejana = Fechas.hoy().plusDays(10);
        exigir(post_(FECHAS, e.token(), Map.of("nombre", "Remate", "mes", lejana.getMonthValue(),
                "dia", lejana.getDayOfMonth(), "anio", lejana.getYear())), 201);
        assertThat(avisosDeFechas()).anySatisfy(a -> assertThat(a.path("titulo").asText()).isEqualTo("Remate sin campaña"));
        assertThat(put_("/api/v1/parametros/DIAS_AVISO_FECHA_ESPECIAL", e.token(), Map.of("valor", "7")).estado())
                .isEqualTo(200);
        assertThat(avisosDeFechas()).noneSatisfy(a ->
                assertThat(a.path("titulo").asText()).isEqualTo("Remate sin campaña"));
    }

    @Test
    void resultadosPorCanalFrenteAlPeriodoBase() {
        String polo = producto("POLO", 20, 40, null, 40);
        String gorra = producto("GORRA", 10, 20, null, 40);
        // Período base (5 días antes del inicio de la campaña): 8 polos por la página, sin promoción.
        String base = vendido(polo, 8, 320, Fechas.hoy().minusDays(7));
        sql(baseDe(e.id()), "UPDATE venta SET canal = 'WEB' WHERE id = '" + base + "'");
        vendido(gorra, 4, 80, Fechas.hoy().minusDays(7));

        String regalos = crearPromocion("Regalos 15 %", "DESCUENTO", Map.of("porcentaje", 15,
                "productos", List.of(polo), "desde", dias(-4)));
        String id = crearCampana(campana("DIA-MADRE", -4, 6, "canales", List.of("WHATSAPP", "WEB"),
                "destacados", List.of(Map.of("productoId", polo)), "promociones", List.of(regalos)))
                .path("id").asText();
        // En la campaña: 7 por WhatsApp, 5 por la página y 3 en el mostrador (fuera de sus canales).
        String w = vendido(polo, 7, 238, Fechas.hoy().minusDays(2));
        sql(baseDe(e.id()), "UPDATE venta SET canal = 'WHATSAPP' WHERE id = '" + w + "'");
        String p = vendido(polo, 5, 170, Fechas.hoy().minusDays(1));
        sql(baseDe(e.id()), "UPDATE venta SET canal = 'WEB' WHERE id = '" + p + "'");
        vendido(polo, 3, 102, null);
        String anulada = vendido(polo, 2, 68, null);
        sql(baseDe(e.id()), "UPDATE venta SET canal = 'WEB' WHERE id = '" + anulada + "'");
        exigir(post_(VENTAS + "/" + anulada + "/anulacion", e.token(), Map.of("motivo", "Prueba")), 200);

        JsonNode r = exigir(get_(CAMPANAS + "/" + id + "/resultados", e.token()), 200);
        assertThat(r.path("desde").asText()).isEqualTo(dias(-4));
        assertThat(r.path("hasta").asText()).isEqualTo(dias(0));
        assertThat(r.path("baseDesde").asText()).isEqualTo(dias(-9));
        assertThat(r.path("baseHasta").asText()).isEqualTo(dias(-5));
        JsonNode t = r.path("total");
        assertThat(t.path("unidades").decimalValue()).isEqualByComparingTo("12");
        assertThat(t.path("bruto").decimalValue()).isEqualByComparingTo("480");
        assertThat(t.path("descuento").decimalValue()).isEqualByComparingTo("72");
        assertThat(t.path("neto").decimalValue()).isEqualByComparingTo("408");
        assertThat(t.path("costo").decimalValue()).isEqualByComparingTo("240");
        assertThat(t.path("margen").decimalValue()).isEqualByComparingTo("168");
        assertThat(r.path("porCanal").path("WHATSAPP").path("unidades").decimalValue()).isEqualByComparingTo("7");
        assertThat(r.path("porCanal").path("WEB").path("unidades").decimalValue()).isEqualByComparingTo("5");
        assertThat(r.path("porCanal").has("MOSTRADOR")).isFalse();
        assertThat(r.path("base").path("unidades").decimalValue()).isEqualByComparingTo("8");
        assertThat(r.path("variacionUnidades").decimalValue()).isEqualByComparingTo("50.0");
        assertThat(r.path("variacionNeto").decimalValue()).isEqualByComparingTo("27.5");

        JsonNode soloWhatsapp = exigir(get_(CAMPANAS + "/" + id + "/resultados?canal=WHATSAPP", e.token()), 200);
        assertThat(soloWhatsapp.path("total").path("unidades").decimalValue()).isEqualByComparingTo("7");
        assertThat(soloWhatsapp.path("base").path("unidades").decimalValue()).isEqualByComparingTo("0");
        assertThat(soloWhatsapp.has("variacionUnidades")).isFalse();
        assertThat(get_(CAMPANAS + "/" + id + "/resultados?canal=TV", e.token()).estado()).isEqualTo(400);
    }

    // ---------- Cambio margen-ventas-sin-costo ----------

    private void canal(String ventaId, String canal) {
        sql(baseDe(e.id()), "UPDATE venta SET canal = '" + canal + "' WHERE id = '" + ventaId + "'");
    }

    private static void vacio(JsonNode cifras, String campo) {
        assertThat(cifras.path(campo).isNumber()).as(cifras.toString()).isFalse();
    }

    @Test
    void resultadosConUnProductoSinCosto() {
        String polo = producto("POLO", 22, 40, null, 20);
        String bolsa = producto("BOLSA", 0, 5, null, 20);
        String id = crearCampana(campana("BOLSAS", -4, 6, "canales", List.of("WHATSAPP", "WEB"),
                "destacados", List.of(Map.of("productoId", polo), Map.of("productoId", bolsa)))).path("id").asText();
        canal(vendido(polo, 10, 400, Fechas.hoy().minusDays(1)), "WHATSAPP");
        canal(vendido(bolsa, 10, 50, Fechas.hoy().minusDays(1)), "WEB");

        JsonNode r = exigir(get_(CAMPANAS + "/" + id + "/resultados", e.token()), 200);
        JsonNode t = r.path("total");
        assertThat(t.path("neto").decimalValue()).isEqualByComparingTo("450");
        assertThat(t.path("costo").decimalValue()).isEqualByComparingTo("220");
        assertThat(t.path("margen").decimalValue()).isEqualByComparingTo("180");
        assertThat(t.path("unidadesSinCosto").decimalValue()).isEqualByComparingTo("10");
        assertThat(t.path("netoSinCosto").decimalValue()).isEqualByComparingTo("50");
        assertThat(r.path("productosSinCosto")).hasSize(1);
        JsonNode b = r.path("productosSinCosto").get(0);
        assertThat(b.path("productoId").asText()).isEqualTo(bolsa);
        assertThat(b.path("codigo").asText()).isEqualTo("BOLSA");
        assertThat(b.path("nombre").asText()).isEqualTo("Producto BOLSA");
        assertThat(b.path("unidades").decimalValue()).isEqualByComparingTo("10");
        assertThat(b.path("neto").decimalValue()).isEqualByComparingTo("50");

        // Canal sin ningún costo: WhatsApp con su margen, la página sin margen.
        JsonNode whatsapp = r.path("porCanal").path("WHATSAPP");
        assertThat(whatsapp.path("margen").decimalValue()).isEqualByComparingTo("180");
        assertThat(whatsapp.path("netoSinCosto").decimalValue()).isEqualByComparingTo("0");
        JsonNode web = r.path("porCanal").path("WEB");
        assertThat(web.path("neto").decimalValue()).isEqualByComparingTo("50");
        vacio(web, "costo");
        vacio(web, "margen");
        assertThat(web.path("unidadesSinCosto").decimalValue()).isEqualByComparingTo("10");
        assertThat(web.path("netoSinCosto").decimalValue()).isEqualByComparingTo("50");
        // El período base no vendió: costo y margen en 0.
        assertThat(r.path("base").path("costo").decimalValue()).isEqualByComparingTo("0");
        assertThat(r.path("base").path("margen").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void resultadosDeUnProductoQueRecibioSuCostoAMitadDeLaCampana() {
        String bolsa = producto("BOLSA", 0, 5, null, 5);
        String id = crearCampana(campana("BOLSAS", -4, 6, "destacados", List.of(Map.of("productoId", bolsa))))
                .path("id").asText();
        vendido(bolsa, 5, 25, Fechas.hoy().minusDays(2));
        ingreso(bolsa, "COMPRA", 5, 3);
        vendido(bolsa, 5, 25, null);

        JsonNode t = exigir(get_(CAMPANAS + "/" + id + "/resultados", e.token()), 200).path("total");
        assertThat(t.path("neto").decimalValue()).isEqualByComparingTo("50");
        assertThat(t.path("costo").decimalValue()).isEqualByComparingTo("15");
        assertThat(t.path("margen").decimalValue()).isEqualByComparingTo("10");
        assertThat(t.path("unidadesSinCosto").decimalValue()).isEqualByComparingTo("5");
        assertThat(t.path("netoSinCosto").decimalValue()).isEqualByComparingTo("25");
    }

    @Test
    void resultadosDeUnaCampanaSinVentas() {
        String polo = producto("POLO", 22, 40, null, 20);
        String id = crearCampana(campana("NUEVA", -1, 6, "destacados", List.of(Map.of("productoId", polo))))
                .path("id").asText();
        JsonNode r = exigir(get_(CAMPANAS + "/" + id + "/resultados", e.token()), 200);
        assertThat(r.path("total").path("costo").decimalValue()).isEqualByComparingTo("0");
        assertThat(r.path("total").path("margen").decimalValue()).isEqualByComparingTo("0");
        assertThat(r.path("total").path("netoSinCosto").decimalValue()).isEqualByComparingTo("0");
        assertThat(r.path("productosSinCosto").isArray()).isTrue();
        assertThat(r.path("productosSinCosto")).isEmpty();
    }
}
