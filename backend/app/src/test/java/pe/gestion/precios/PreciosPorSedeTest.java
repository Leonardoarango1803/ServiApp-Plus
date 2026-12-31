package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.simuladores.PruebaSimuladores;

/**
 * Cambio limitar-ventas-por-sede (issue #16): un usuario limitado a NORTE no cambia precios programados ni promociones
 * de CENTRO o de toda la empresa, y ve los resultados de una campaña con las ventas de su sede.
 */
class PreciosPorSedeTest extends PruebaSimuladores {

    private static final String CAMPANAS = "/api/v1/campanas";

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
    }

    private Map<String, Object> descuento(String nombre, String... sedes) {
        return promocion(nombre, "DESCUENTO", Map.of("porcentaje", 10, "productos", List.of(polo),
                "sedes", List.of(sedes)));
    }

    private String nueva(String nombre, String... sedes) {
        return exigir(post_(PROMOCIONES, e.token(), descuento(nombre, sedes)), 201).path("id").asText();
    }

    private Map<String, Object> campana(String codigo, List<String> promociones) {
        return new HashMap<>(Map.of("codigo", codigo, "nombre", "Campaña " + codigo, "desde",
                Fechas.hoy().minusDays(2).toString(), "hasta", Fechas.hoy().plusDays(5).toString(),
                "promociones", promociones));
    }

    private String crearCampana(String codigo, String... promociones) {
        return exigir(post_(CAMPANAS, e.token(), campana(codigo, List.of(promociones))), 201).path("id").asText();
    }

    private JsonNode promo(String id) {
        return exigir(get_(PROMOCIONES + "/" + id, e.token()), 200);
    }

    private static List<String> nombres(JsonNode lista) {
        return elementos(lista).stream().map(x -> x.path("nombre").asText()).toList();
    }

    @Test
    void precioProgramadoDeOtraSede() {
        String url = "/api/v1/productos/" + polo + "/precios-sede/";
        Map<String, Object> cambio = Map.of("precio", 36, "desde", Fechas.hoy().plusDays(1).toString());
        String[] programados = new String[2];
        String[] sedes = {centro, norte};
        for (int i = 0; i < 2; i++) {
            for (JsonNode p : exigir(put_(url + sedes[i], e.token(), cambio), 200)) {
                if (sedes[i].equals(p.path("sedeId").asText())) {
                    programados[i] = p.path("programados").get(0).path("id").asText();
                }
            }
        }
        prohibida(delete_(PRECIOS + "/programados/" + programados[0], delNorte));
        assertThat(exigir(get_(url.substring(0, url.length() - 1), e.token()), 200).toString())
                .contains(programados[0]);
        assertThat(delete_(PRECIOS + "/programados/" + programados[1], delNorte).estado()).isBetween(200, 299);
        assertThat(delete_(PRECIOS + "/programados/" + programados[0], e.token()).estado()).isBetween(200, 299);
    }

    @Test
    void verSoloLasPromocionesDeMisSedes() {
        String deCentro = nueva("Centro", centro);
        String deAmbas = nueva("Ambas", centro, norte);
        String deTodas = nueva("Todas");
        nueva("Norte", norte);
        assertThat(nombres(exigir(get_(PROMOCIONES, delNorte), 200))).containsExactlyInAnyOrder("Ambas", "Todas",
                "Norte");
        assertThat(get_(PROMOCIONES + "/" + deCentro, delNorte).estado()).isEqualTo(404);
        exigir(get_(PROMOCIONES + "/" + deAmbas, delNorte), 200);
        exigir(get_(PROMOCIONES + "/" + deTodas, delNorte), 200);
        assertThat(exigir(get_(PROMOCIONES, e.token()), 200)).hasSize(4);
    }

    @Test
    void cambiarPromocionesDeOtraSedeODeTodas() {
        prohibida(post_(PROMOCIONES, delNorte, descuento("Nueva")));
        prohibida(post_(PROMOCIONES, delNorte, descuento("Nueva", centro)));
        prohibida(post_(PROMOCIONES, delNorte, descuento("Nueva", centro, norte)));
        assertThat(exigir(get_(PROMOCIONES, e.token()), 200)).isEmpty();
        String suya = exigir(post_(PROMOCIONES, delNorte, descuento("Suya", norte)), 201).path("id").asText();

        String[] ajenas = {nueva("Centro", centro), nueva("Ambas", centro, norte), nueva("Todas")};
        for (String id : ajenas) {
            JsonNode antes = promo(id);
            prohibida(put_(PROMOCIONES + "/" + id, delNorte, descuento("Tomada", norte)));
            prohibida(patch_(PROMOCIONES + "/" + id + "/estado", delNorte, Map.of("estado", "PAUSADA")));
            assertThat(promo(id)).isEqualTo(antes);
            exigir(patch_(PROMOCIONES + "/" + id + "/estado", e.token(), Map.of("estado", "PAUSADA")), 200);
            prohibida(patch_(PROMOCIONES + "/" + id + "/estado", delNorte, Map.of("estado", "ACTIVA")));
        }
        // La suya: la edita y la pausa, pero no la lleva a otra sede ni a toda la empresa.
        prohibida(put_(PROMOCIONES + "/" + suya, delNorte, descuento("Suya", centro)));
        prohibida(put_(PROMOCIONES + "/" + suya, delNorte, descuento("Suya")));
        exigir(put_(PROMOCIONES + "/" + suya, delNorte, descuento("Suya 2", norte)), 200);
        exigir(patch_(PROMOCIONES + "/" + suya + "/estado", delNorte, Map.of("estado", "PAUSADA")), 200);
        // Una sede que no existe sigue siendo un dato no válido.
        assertThat(post_(PROMOCIONES, e.token(), descuento("Mala", java.util.UUID.randomUUID().toString())).estado())
                .isEqualTo(400);
    }

    @Test
    void campanaConPromocionesDeOtraSede() {
        String deCentro = nueva("Centro", centro);
        String deNorte = nueva("Norte", norte);
        String deTodas = nueva("Todas");
        String id = crearCampana("MADRE", deCentro, deNorte, deTodas);
        String url = CAMPANAS + "/" + id;
        assertThat(nombres(exigir(get_(url, delNorte), 200).path("promociones")))
                .containsExactlyInAnyOrder("Norte", "Todas");
        assertThat(exigir(get_(url, e.token()), 200).path("promociones")).hasSize(3);

        // Quitar la de toda la empresa o vincular la de CENTRO exige poder cambiarlas.
        prohibida(put_(url, delNorte, campana("MADRE", List.of(deNorte))));
        prohibida(post_(CAMPANAS, delNorte, campana("OTRA", List.of(nueva("Centro 2", centro)))));
        assertThat(exigir(get_(url, e.token()), 200).path("promociones")).hasSize(3);

        // Al editar quita la suya, y la de CENTRO, que no ve, se conserva.
        exigir(put_(url, delNorte, campana("MADRE", List.of(deTodas))), 200);
        assertThat(nombres(exigir(get_(url, e.token()), 200).path("promociones")))
                .containsExactlyInAnyOrder("Centro", "Todas");

        prohibida(post_(url + "/cancelacion", delNorte, null));
        assertThat(exigir(get_(url, e.token()), 200).path("estado").asText()).isEqualTo("ACTIVA");
        assertThat(promo(deCentro).path("estado").asText()).isEqualTo("ACTIVA");
        String propia = crearCampana("NORTE-1", deNorte);
        exigir(post_(CAMPANAS + "/" + propia + "/cancelacion", delNorte, null), 200);
        exigir(post_(url + "/cancelacion", e.token(), null), 200);
        assertThat(promo(deCentro).path("estado").asText()).isEqualTo("PAUSADA");
    }

    @Test
    void resultadosDeUnaCampanaPorSede() {
        vendidoEn(centro, polo, 30, Fechas.hoy().minusDays(4));
        vendidoEn(norte, polo, 25, Fechas.hoy().minusDays(4));
        vendidoEn(centro, polo, 70, null);
        vendidoEn(norte, polo, 50, null);
        Map<String, Object> c = campana("MADRE", List.of());
        c.put("destacados", List.of(Map.of("productoId", polo)));
        String url = CAMPANAS + "/" + exigir(post_(CAMPANAS, e.token(), c), 201).path("id").asText() + "/resultados";
        JsonNode mios = exigir(get_(url, delNorte), 200);
        assertThat(mios.path("total").path("unidades").decimalValue()).isEqualByComparingTo("50");
        assertThat(mios.path("base").path("unidades").decimalValue()).isEqualByComparingTo("25");
        assertThat(mios.path("total").path("neto").decimalValue()).isEqualByComparingTo("2000");
        JsonNode todos = exigir(get_(url, e.token()), 200);
        assertThat(todos.path("total").path("unidades").decimalValue()).isEqualByComparingTo("120");
        assertThat(todos.path("base").path("unidades").decimalValue()).isEqualByComparingTo("55");
    }
}
