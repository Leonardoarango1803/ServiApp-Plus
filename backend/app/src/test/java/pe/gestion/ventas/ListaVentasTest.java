package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.PruebaResumenesYNotas;

/** Cambio listar-ventas-y-buscar-para-vender: la lista de ventas de una sede y la venta por su número. */
class ListaVentasTest extends PruebaResumenesYNotas {

    private static final String BUSQUEDA = VENTAS + "/busqueda?numero=";

    private JsonNode lista(String token, String filtros) {
        return exigir(get_(VENTAS + filtros, token), 200);
    }

    private static List<String> ids(JsonNode pagina) {
        return elementos(pagina.path("contenido")).stream().map(v -> v.path("id").asText()).toList();
    }

    private String vendida(String producto, Object... pagos) {
        List<Map<String, Object>> p = new java.util.ArrayList<>();
        for (int i = 0; i < pagos.length; i += 2) p.add(pago((String) pagos[i], pagos[i + 1]));
        return exigir(vender(null, null, List.of(linea(producto, 1)), p), 201).path("id").asText();
    }

    private void mover(String venta, OffsetDateTime momento) {
        sql(base(), "UPDATE venta SET fecha_hora = '" + momento + "' WHERE id = '" + venta + "'");
    }

    private void negada(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("ACCESO_DENEGADO");
    }

    private String cajera(String nombre) {
        return usuarioDeSede(nombre, Set.of("VENTAS:VER", "VENTAS:CREAR"), principal);
    }

    @Test
    void elCajeroVeLasVentasDeHoySinElTotal() {
        String polo = producto("POLO", 20, 50, null, 20);
        String gorra = producto("GORRA", 10, 30, null, 20);
        String ana = cliente("DNI", "45678912", "Ana Ruiz");
        String primera = vendida(polo, "EFECTIVO", 30, "YAPE", 20);
        String segunda = exigir(vender(ana, null, List.of(linea(polo, 1), linea(gorra, 2)),
                List.of(pago("EFECTIVO", 110))), 201).path("id").asText();
        String cajera = cajera("Rosa");

        JsonNode r = lista(cajera, "");
        assertThat(ids(r)).containsExactly(segunda, primera);
        assertThat(r.path("total").asLong()).isEqualTo(2);
        Set<String> campos = new TreeSet<>();
        r.fieldNames().forEachRemaining(campos::add);
        assertThat(campos).containsExactly("contenido", "pagina", "tamano", "total");
        JsonNode v = r.path("contenido").get(0);
        assertThat(v.path("cliente").asText()).isEqualTo("Ana Ruiz");
        assertThat(v.path("productos").asInt()).isEqualTo(2);
        assertThat(d(v.path("total"))).isEqualByComparingTo("110");
        assertThat(v.path("estado").asText()).isEqualTo("CONFIRMADA");
        assertThat(v.path("canal").asText()).isEqualTo("MOSTRADOR");
        assertThat(v.path("comprobante").asText()).startsWith("B001-");
        assertThat(v.path("numero").asLong()).isGreaterThan(r.path("contenido").get(1).path("numero").asLong());

        JsonNode yape = lista(cajera, "?medioPago=YAPE");
        assertThat(ids(yape)).containsExactly(primera);
        assertThat(yape.path("contenido").get(0).path("pagos")).hasSize(2);
        sql(base(), "UPDATE venta SET canal = 'WEB', origen = 'WEB' WHERE id = '" + primera + "'");
        assertThat(lista(cajera, "?medioPago=YAPE").path("contenido").get(0).path("canal").asText()).isEqualTo("WEB");
        assertThat(ids(lista(cajera, "?pagina=1&tamano=1"))).containsExactly(primera);
        assertThat(get_(VENTAS, usuarioDeSede("Alma", Set.of("INVENTARIO:VER"), principal)).estado()).isEqualTo(403);
    }

    @Test
    void lasAnuladasYDevueltasSeFiltranJuntas() {
        String polo = producto("POLO", 20, 50, null, 20);
        String normal = vendida(polo, "EFECTIVO", 50);
        String anulada = vendida(polo, "EFECTIVO", 50);
        String parcial = exigir(vender(null, null, List.of(linea(polo, 2)), List.of(pago("EFECTIVO", 100))), 201)
                .path("id").asText();
        String devuelta = vendida(polo, "EFECTIVO", 50);
        exigir(anular(anulada), 200);
        ok(devolver(parcial, 1), 201);
        ok(devolver(devuelta, 1), 201);

        assertThat(ids(lista(e.token(), "?estado=ANULADAS_Y_DEVUELTAS"))).containsExactly(devuelta, parcial, anulada);
        assertThat(ids(lista(e.token(), "?estado=ANULADA"))).containsExactly(anulada);
        assertThat(ids(lista(e.token(), "?estado=DEVUELTA"))).containsExactly(devuelta);
        assertThat(ids(lista(e.token(), "?estado=CONFIRMADA"))).containsExactly(parcial, normal);
        for (JsonNode v : lista(e.token(), "").path("contenido")) {
            assertThat(v.path("conDevolucion").asBoolean()).as(v.toString())
                    .isEqualTo(Set.of(parcial, devuelta).contains(v.path("id").asText()));
        }
        assertThat(get_(VENTAS + "?estado=OTRO", e.token()).estado()).isEqualTo(400);
    }

    @Test
    void otrasFechasPidenVerElResumen() {
        String polo = producto("POLO", 20, 50, null, 20);
        LocalDate hoy = Fechas.hoy();
        OffsetDateTime medianoche = hoy.atStartOfDay(Fechas.ZONA).toOffsetDateTime();
        String deAyer = vendida(polo, "EFECTIVO", 50);
        String deHoy = vendida(polo, "EFECTIVO", 50);
        mover(deAyer, medianoche.minusSeconds(1));
        mover(deHoy, medianoche);
        String cajera = cajera("Rosa");
        String encargada = usuarioDeSede("Eva", Set.of("VENTAS:VER", "VENTAS:REPORTE"), principal);

        assertThat(ids(lista(cajera, ""))).containsExactly(deHoy);
        assertThat(ids(lista(cajera, "?desde=" + hoy + "&hasta=" + hoy))).containsExactly(deHoy);
        LocalDate ayer = hoy.minusDays(1);
        for (String f : List.of("?desde=" + ayer, "?hasta=" + ayer, "?desde=" + ayer + "&hasta=" + ayer,
                "?desde=" + hoy + "&hasta=" + hoy.plusDays(1), "?desde=" + hoy.minusDays(400))) {
            negada(get_(VENTAS + f, cajera));
        }
        assertThat(ids(lista(encargada, "?desde=" + hoy.minusDays(6)))).containsExactly(deHoy, deAyer);
        assertThat(ids(lista(encargada, "?hasta=" + ayer))).containsExactly(deAyer);
        assertThat(get_(VENTAS + "?desde=" + hoy.minusDays(91), encargada).estado()).isEqualTo(200);
        assertThat(get_(VENTAS + "?desde=" + hoy.minusDays(92), encargada).estado()).isEqualTo(400);
        assertThat(get_(VENTAS + "?desde=" + hoy + "&hasta=" + ayer, encargada).estado()).isEqualTo(400);
    }

    @Test
    void cadaUnoVeSoloSusSedes() {
        String polo = producto("POLO", 20, 50, null, 20);
        String deCentro = vendida(polo, "EFECTIVO", 50);
        String norte = sedeConTienda(polo);
        String delNorte = usuarioDeSede("Nora", Set.of("VENTAS:VER"), norte);

        assertThat(get_(VENTAS + "?sedeId=" + principal, delNorte).codigo()).isEqualTo("SEDE_NO_PERMITIDA");
        assertThat(ids(lista(delNorte, ""))).isEmpty();
        JsonNode venta = lista(e.token(), "?sedeId=" + principal).path("contenido").get(0);
        assertThat(venta.path("id").asText()).isEqualTo(deCentro);
        assertThat(get_(BUSQUEDA + venta.path("comprobante").asText(), delNorte).estado()).isEqualTo(404);
        assertThat(get_(BUSQUEDA + venta.path("numero").asText(), delNorte).estado()).isEqualTo(404);
        assertThat(get_(BUSQUEDA + venta.path("numero").asText() + "&sedeId=" + principal, delNorte).codigo())
                .isEqualTo("SEDE_NO_PERMITIDA");
    }

    private String sedeConTienda(String producto) {
        String norte = nuevaSede("NORTE", "Norte");
        tiendaDeSede(norte, "T-NOR", producto, 5);
        return norte;
    }

    @Test
    void unaVentaDeOtroDiaSeEncuentraPorSuNumeroOSuComprobante() {
        siguiente("B001", 84);
        String polo = producto("POLO", 20, 50, null, 20);
        String id = vendida(polo, "EFECTIVO", 50);
        String cajera = cajera("Rosa");
        long numero = lista(cajera, "").path("contenido").get(0).path("numero").asLong();
        mover(id, OffsetDateTime.now().minusDays(7));
        assertThat(ids(lista(cajera, ""))).isEmpty();

        for (String n : List.of("" + numero, " " + numero + " ", "B001-84", "b001-84", "b001 - 84", "B001-00000084")) {
            JsonNode v = exigir(ejecutar(get(VENTAS + "/busqueda").param("numero", n), cajera, null), 200);
            assertThat(v.path("id").asText()).as(n).isEqualTo(id);
            assertThat(v.path("comprobante").asText()).isEqualTo("B001-84");
        }
        for (String n : List.of("999999", "B001-85", "F001-84", "hola", "99999999999999999999")) {
            assertThat(get_(BUSQUEDA + n, cajera).estado()).as(n).isEqualTo(404);
        }
        assertThat(get_(BUSQUEDA, cajera).estado()).isEqualTo(400);

        exigir(anular(id), 200);
        String nota = numero(notasDe(boletaOFactura(id).get("id")).get(0));
        assertThat(exigir(get_(BUSQUEDA + nota, cajera), 200).path("id").asText()).isEqualTo(id);
        desactivarFacturacion();
        JsonNode sinModulo = exigir(get_(BUSQUEDA + numero, cajera), 200);
        assertThat(sinModulo.has("comprobante")).isFalse();
        assertThat(get_(BUSQUEDA + "B001-84", cajera).estado()).isEqualTo(404);
    }

    @Test
    void unaVentaAlPersonalLlevaSuNombre() {
        String polo = producto("POLO", 20, 50, null, 20);
        String luis = empleado("Luis", "40112233");
        ok(post_(VENTAS, e.token(), Map.of("empleadoId", luis, "lineas", List.of(linea(polo, 1)), "pagos",
                List.of(pago("PLANILLA", 50)))), 201);
        JsonNode v = lista(cajera("Rosa"), "").path("contenido").get(0);
        assertThat(v.path("empleado").asText()).isEqualTo("Luis Prueba");
        assertThat(v.has("cliente")).isFalse();
    }
}
