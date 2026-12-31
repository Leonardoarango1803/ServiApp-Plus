package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio limitar-ventas-por-sede (issue #16): las simulaciones de un usuario limitado a NORTE parten de las ventas de
 * su sede, y un escenario guardado solo lo ve quien tiene acceso a las sedes con que se calculó.
 */
class SimuladoresPorSedeTest extends PruebaSimuladores {

    private static final String ESCENARIOS = SIMULADORES + "/escenarios";

    private final LocalDate hoy = Fechas.hoy();
    private String centro;
    private String norte;
    private String delNorte;
    private String polo;

    @BeforeEach
    void prepararSedes() {
        centro = sedeCentral();
        norte = sedeNorte();
        delNorte = usuarioDeSedes("nora", norte);
        polo = producto("POLO", 20, 40, null, 500);
        surtir(polo, norte, 500, 20);
        vendidoEn(centro, polo, 80, hoy.minusDays(10));
        vendidoEn(norte, polo, 20, hoy.minusDays(10));
    }

    private Map<String, Object> promo(int desde, int hasta, String... sedes) {
        Map<String, Object> p = promocion("Polos 15", "DESCUENTO", Map.of("porcentaje", 15, "productos",
                List.of(polo), "sedes", List.of(sedes)));
        p.put("desde", hoy.plusDays(desde).toString());
        p.put("hasta", hoy.plusDays(hasta).toString());
        return new HashMap<>(Map.of("promocion", p));
    }

    private Map<String, Object> precio() {
        return new HashMap<>(Map.of("productoIds", List.of(polo), "precio", 44, "desde", hoy.minusDays(3).toString()));
    }

    private String guardar(String token, String tipo, Map<String, Object> simulacion) {
        return exigir(post_(ESCENARIOS, token, Map.of("nombre", "Escenario", "tipo", tipo, "simulacion", simulacion)),
                201).path("id").asText();
    }

    private static void unidades(JsonNode valor, int esperadas) {
        assertThat(valor.decimalValue()).isEqualByComparingTo(String.valueOf(esperadas));
    }

    @Test
    void simularConLasVentasDeMiSede() {
        String url = SIMULADORES + "/simulacion-precio";
        unidades(exigir(post_(url, delNorte, precio()), 200).path("total").path("unidadesBase"), 20);
        unidades(exigir(post_(url, e.token(), precio()), 200).path("total").path("unidadesBase"), 100);

        // La promoción dura lo mismo que el período base: estima lo que se vendió en él.
        Map<String, Object> s = promo(1, 20);
        s.put("baseDesde", hoy.minusDays(20).toString());
        s.put("baseHasta", hoy.minusDays(1).toString());
        String promocion = SIMULADORES + "/simulacion-promocion";
        unidades(exigir(post_(promocion, delNorte, s), 200).path("total").path("sinPromocion").path("unidades"), 20);
        unidades(exigir(post_(promocion, e.token(), s), 200).path("total").path("sinPromocion").path("unidades"), 100);
        prohibida(post_(promocion, delNorte, promo(1, 20, centro)));
        exigir(post_(promocion, delNorte, promo(1, 20, norte)), 200);
    }

    @Test
    void simularUnaCampanaConLoDeMiSede() {
        Map<String, Object> enCentro = new HashMap<>((Map<String, Object>) promoDe(centro));
        Map<String, Object> enNorte = new HashMap<>((Map<String, Object>) promoDe(norte));
        enCentro.put("nombre", "Centro");
        enNorte.put("nombre", "Norte");
        List<String> ids = List.of(exigir(post_(PROMOCIONES, e.token(), enCentro), 201).path("id").asText(),
                exigir(post_(PROMOCIONES, e.token(), enNorte), 201).path("id").asText());
        String campana = exigir(post_("/api/v1/campanas", e.token(), Map.of("codigo", "MADRE", "nombre", "Madre",
                "desde", hoy.plusDays(1).toString(), "hasta", hoy.plusDays(20).toString(), "promociones", ids)), 201)
                .path("id").asText();
        Map<String, Object> s = Map.of("campanaId", campana, "baseDesde", hoy.minusDays(20).toString(),
                "baseHasta", hoy.minusDays(1).toString());
        JsonNode mia = exigir(post_(SIMULADORES + "/simulacion-campana", delNorte, s), 200).path("resultado");
        assertThat(elementos(mia.path("promociones"))).extracting(p -> p.path("nombre").asText())
                .containsExactly("Norte");
        unidades(mia.path("productos").get(0).path("sinPromociones").path("unidades"), 20);
        JsonNode toda = exigir(post_(SIMULADORES + "/simulacion-campana", e.token(), s), 200).path("resultado");
        assertThat(toda.path("promociones")).hasSize(2);
        unidades(toda.path("productos").get(0).path("sinPromociones").path("unidades"), 100);
    }

    private Object promoDe(String sede) {
        return promo(1, 20, sede).get("promocion");
    }

    @Test
    void escenarioDeTodaLaEmpresa() {
        String url = ESCENARIOS + "/" + guardar(e.token(), "PRECIO", precio());
        assertThat(exigir(get_(ESCENARIOS, delNorte), 200)).isEmpty();
        assertThat(get_(url, delNorte).estado()).isEqualTo(404);
        assertThat(get_(url + "/comparacion", delNorte).estado()).isEqualTo(404);
        for (String formato : List.of("csv", "xlsx")) {
            assertThat(get_(url + "?formato=" + formato, delNorte).estado()).isEqualTo(404);
            assertThat(get_(url + "/comparacion?formato=" + formato, delNorte).estado()).isEqualTo(404);
        }
        assertThat(delete_(url, delNorte).estado()).isEqualTo(404);
        exigir(get_(url, e.token()), 200);

        String promocion = ESCENARIOS + "/" + guardar(e.token(), "PROMOCION", promo(1, 5, norte)) + "/promocion";
        assertThat(post_(promocion, delNorte, Map.of()).estado()).isEqualTo(404);
        exigir(post_(promocion, e.token(), Map.of()), 200);
    }

    @Test
    void escenarioDeUnaSede() {
        String dePrecio = guardar(delNorte, "PRECIO", precio());
        String dePromocion = guardar(delNorte, "PROMOCION", promo(-3, 5));
        vendidoEn(centro, polo, 7, hoy.minusDays(1));
        vendidoEn(norte, polo, 4, hoy.minusDays(1));

        // Lo ven la tienda y el dueño, y para los dos se compara con lo vendido en NORTE.
        for (String token : List.of(delNorte, e.token())) {
            assertThat(exigir(get_(ESCENARIOS, token), 200)).hasSize(2);
            for (String id : List.of(dePrecio, dePromocion)) {
                unidades(exigir(get_(ESCENARIOS + "/" + id + "/comparacion", token), 200).path("total")
                        .path("unidades").path("real"), 4);
            }
        }
        // Otra tienda no lo ve.
        String delCentro = usuarioDeSedes("cesar", centro);
        assertThat(exigir(get_(ESCENARIOS, delCentro), 200)).isEmpty();
        assertThat(get_(ESCENARIOS + "/" + dePrecio, delCentro).estado()).isEqualTo(404);

        // La promoción sin sede alcanza a toda la empresa: la tienda la simula, pero no la crea.
        prohibida(post_(ESCENARIOS + "/" + dePromocion + "/promocion", delNorte, Map.of()));
        assertThat(exigir(get_(PROMOCIONES, e.token()), 200)).isEmpty();
        assertThat(delete_(ESCENARIOS + "/" + dePrecio, delNorte).estado()).isEqualTo(204);
    }
}
