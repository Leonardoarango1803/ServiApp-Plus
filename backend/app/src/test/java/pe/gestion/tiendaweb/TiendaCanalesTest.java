package pe.gestion.tiendaweb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio promociones-por-canal, tarea 3.1: precios por canal y ofertas relámpago en el catálogo público, y la página
 * pública de una campaña.
 */
class TiendaCanalesTest extends PruebaTiendaWeb {

    private static final String CAMPANAS = "/api/v1/campanas";

    private JsonNode productoPublico(String producto) {
        return exigir(verPublico("/productos/" + producto), 200);
    }

    private JsonNode canal(JsonNode precios, String canal) {
        for (JsonNode p : precios) {
            if (p.path("canal").asText().equals(canal)) return p;
        }
        throw new AssertionError("Sin precio para " + canal + ": " + precios);
    }

    @Test
    void preciosPorCanalYOfertaRelampago() {
        String polo = producto("POLO", 20, 40, null, 20);
        crearPromocion("Relámpago", "PRECIO_OFERTA", Map.of("precioOferta", 29.90, "productos", List.of(polo),
                "canales", List.of("WHATSAPP"), "horaDesde", "00:00", "horaHasta", "23:59:59", "cupo", 3));
        tiendaLista(polo, "mostrarCupo", true);

        JsonNode p = productoPublico(polo);
        assertThat(p.path("precioBase").decimalValue()).isEqualByComparingTo("40");
        assertThat(p.path("precioVigente").decimalValue()).isEqualByComparingTo("29.90");
        assertThat(canal(p.path("preciosPorCanal"), "WHATSAPP").path("vigente").decimalValue())
                .isEqualByComparingTo("29.90");
        assertThat(canal(p.path("preciosPorCanal"), "WEB").path("vigente").decimalValue())
                .isEqualByComparingTo("40");
        assertThat(p.path("oferta").path("hasta").asText()).isNotBlank();
        assertThat(p.path("oferta").path("horaFin").asText()).startsWith("23:59");
        assertThat(p.path("oferta").path("cupoRestante").decimalValue()).isEqualByComparingTo("3");
        JsonNode articulo = exigir(verPublico("/productos"), 200).path("contenido").get(0);
        assertThat(articulo.path("oferta").path("cupoRestante").decimalValue()).isEqualByComparingTo("3");
        assertThat(articulo.path("preciosPorCanal")).hasSize(2);

        // Sin mostrar el cupo, la oferta muestra solo la hora de fin.
        configurar("mostrarCupo", false);
        assertThat(exigir(get_(TW, e.token()), 200).path("mostrarCupo").asBoolean()).isFalse();
        assertThat(productoPublico(polo).path("oferta").has("cupoRestante")).isFalse();

        // Agotado el cupo, el precio normal en los dos canales.
        registrarOk(pedido("WHATSAPP", List.of(lineaPedido(polo, 3)), recojo(), 89.70));
        JsonNode agotado = productoPublico(polo);
        assertThat(agotado.path("precioVigente").decimalValue()).isEqualByComparingTo("40");
        assertThat(agotado.has("oferta")).isFalse();
        assertThat(agotado.has("preciosPorCanal")).isFalse();
    }

    @Test
    void paginaPublicaDeLaCampana() throws Exception {
        String polo = producto("POLO", 20, 40, null, 20);
        String gorra = producto("GORRA", 10, 20, null, 20);
        String regalos = crearPromocion("Regalos 15 %", "DESCUENTO", Map.of("porcentaje", 15,
                "productos", List.of(polo)));
        tiendaLista(polo);
        Map<String, Object> c = new HashMap<>(Map.of("codigo", "DIA-MADRE-2027", "nombre", "Día de la Madre",
                "descripcion", "Regalos para mamá", "desde", Fechas.hoy().minusDays(1).toString(),
                "hasta", Fechas.hoy().plusDays(5).toString(), "canales", List.of("WHATSAPP", "WEB"),
                "destacados", List.of(Map.of("productoId", polo), Map.of("productoId", gorra)),
                "promociones", List.of(regalos)));
        String id = exigir(post_(CAMPANAS, e.token(), c), 201).path("id").asText();

        JsonNode pagina = exigir(verPublico("/campanas/dia-madre-2027"), 200);
        assertThat(pagina.path("nombre").asText()).isEqualTo("Día de la Madre");
        assertThat(pagina.path("descripcion").asText()).isEqualTo("Regalos para mamá");
        assertThat(pagina.has("banner")).isFalse();
        // La gorra no está publicada en la tienda: no aparece.
        assertThat(pagina.path("destacados")).hasSize(1);
        assertThat(pagina.path("destacados").get(0).path("id").asText()).isEqualTo(polo);
        assertThat(pagina.path("destacados").get(0).path("precioVigente").decimalValue()).isEqualByComparingTo("34");
        assertThat(pagina.path("promociones").get(0).path("nombre").asText()).isEqualTo("Regalos 15 %");
        assertThat(verPublico("/campanas/DIA-MADRE-2027/banner").estado()).isEqualTo(404);

        // Banner.
        MockMultipartFile archivo = new MockMultipartFile("archivo", "banner.png", MediaType.IMAGE_PNG_VALUE,
                png(800, 300));
        Respuesta subido = ejecutar(multipart(HttpMethod.PUT, CAMPANAS + "/" + id + "/banner").file(archivo),
                e.token(), null);
        assertThat(subido.estado()).as(subido.cuerpo().toString()).isEqualTo(200);
        assertThat(subido.cuerpo().path("conBanner").asBoolean()).isTrue();
        assertThat(exigir(verPublico("/campanas/DIA-MADRE-2027"), 200).path("banner").asText())
                .isEqualTo("campanas/DIA-MADRE-2027/banner");
        assertThat(verPublico("/campanas/DIA-MADRE-2027/banner").estado()).isEqualTo(200);

        // Fuera de su vigencia, solo en el mostrador o cancelada: 404.
        c.put("codigo", "FUTURA");
        c.put("desde", Fechas.hoy().plusDays(3).toString());
        c.put("promociones", List.of());
        exigir(post_(CAMPANAS, e.token(), c), 201);
        assertThat(verPublico("/campanas/FUTURA").estado()).isEqualTo(404);
        c.put("codigo", "MOSTRADOR");
        c.put("desde", Fechas.hoy().toString());
        c.put("canales", List.of("MOSTRADOR"));
        exigir(post_(CAMPANAS, e.token(), c), 201);
        assertThat(verPublico("/campanas/MOSTRADOR").estado()).isEqualTo(404);
        exigir(post_(CAMPANAS + "/" + id + "/cancelacion", e.token(), null), 200);
        assertThat(verPublico("/campanas/DIA-MADRE-2027").estado()).isEqualTo(404);
        assertThat(verPublico("/campanas/NO-EXISTE").estado()).isEqualTo(404);
    }
}
