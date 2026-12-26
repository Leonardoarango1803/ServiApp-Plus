package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.sql.DriverManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.PruebaPrecios;

/**
 * Cambio limitar-ventas-por-sede (issue #16): un usuario limitado a NORTE no corrige reportes, consumos ni cobros de
 * CENTRO, solo ve y cobra la deuda de su sede, y no cambia el modo de ventas de toda la empresa.
 */
class VentasDeOtraSedeTest extends PruebaPrecios {

    private static final String COBROS = "/api/v1/cuentas-por-cobrar/cobros";
    private static final String REPORTES = VENTAS + "/reportes-diarios";

    private String centro;
    private String norte;
    private String delNorte;
    private String uni;

    @BeforeEach
    void prepararSedes() {
        centro = sedeCentral();
        norte = sedeNorte();
        uni = producto("UNI", 1, 1, null, 10000);   // precio 1: la cantidad es el total
        surtir(uni, norte, 10000, 1);
        delNorte = usuarioDeSedes("nora", norte);
    }

    private String cliente(Object limite) {
        Map<String, Object> c = new HashMap<>(Map.of("tipoDocumento", "DNI", "numeroDocumento", "45678912",
                "nombre", "Rosa Huamán"));
        if (limite != null) c.put("limiteCredito", limite);
        return exigir(post_("/api/v1/clientes", e.token(), c), 201).path("id").asText();
    }

    private static Map<String, Object> aCuenta(String producto, String cliente, String sede, int monto) {
        return new HashMap<>(Map.of("sedeId", sede, "clienteId", cliente, "lineas", List.of(linea(producto, monto)),
                "pagos", List.of(pago("A_CUENTA", monto))));
    }

    private String fiado(String cliente, String sede, int monto) {
        return exigir(post_(VENTAS, e.token(), aCuenta(uni, cliente, sede, monto)), 201).path("id").asText();
    }

    private static Map<String, Object> cobro(String cliente, String sede, int monto, String... documentos) {
        Map<String, Object> c = new HashMap<>(Map.of("clienteId", cliente, "sedeId", sede, "medioPago", "YAPE",
                "monto", monto));
        if (documentos.length > 0) c.put("documentos", List.of(documentos));
        return c;
    }

    private Respuesta conClave(String url, String token, String clave, Map<String, Object> cuerpo) {
        return ejecutar(post(url).header("Idempotency-Key", clave), token, cuerpo);
    }

    private JsonNode documento(String cliente, String venta) {
        return elementos(exigir(get_("/api/v1/cuentas-por-cobrar/documentos?clienteId=" + cliente, e.token()), 200))
                .stream().filter(d -> venta.equals(d.path("ventaId").asText())).findFirst().orElseThrow();
    }

    private void debe(String token, String cliente, int monto) {
        assertThat(d(exigir(get_("/api/v1/clientes/" + cliente, token), 200).path("saldo")))
                .isEqualByComparingTo(String.valueOf(monto));
    }

    private JsonNode estadoCuenta(String token, String cliente, String filtros) {
        return exigir(get_("/api/v1/cuentas-por-cobrar/clientes/" + cliente + "/estado-cuenta" + filtros, token), 200);
    }

    // ---------- Reportes, consumos y claves ----------

    @Test
    void reporteDiarioDeOtraSede() {
        modoVentas("AMBOS");
        Map<String, Object> cien = Map.of("total", 100, "pagos", List.of(pago("EFECTIVO", 100)));
        Map<String, Object> diez = Map.of("total", 10, "pagos", List.of(pago("EFECTIVO", 10)));
        Map<String, Object> alta = new HashMap<>(cien);
        alta.put("sedeId", centro);
        String deCentro = exigir(post_(REPORTES, e.token(), alta), 201).path("id").asText();
        alta.put("sedeId", norte);
        String deNorte = exigir(post_(REPORTES, e.token(), alta), 201).path("id").asText();
        JsonNode antes = exigir(get_(REPORTES + "/" + deCentro, e.token()), 200);

        prohibida(put_(REPORTES + "/" + deCentro, delNorte, diez));
        prohibida(put_(REPORTES + "/" + deCentro, delNorte, Map.of("total", 10, "pagos",
                List.of(pago("EFECTIVO", 5)))));   // la sede antes que los datos
        assertThat(exigir(get_(REPORTES + "/" + deCentro, e.token()), 200)).isEqualTo(antes);
        assertThat(d(exigir(put_(REPORTES + "/" + deNorte, delNorte, diez), 200).path("total")))
                .isEqualByComparingTo("10");
        exigir(put_(REPORTES + "/" + deCentro, e.token(), diez), 200);
    }

    @Test
    void consumoDelPersonalDeOtraSede() {
        modoVentas("AMBOS");
        String anyi = empleado("Anyi", "40000001");
        String consumo = exigir(post_(VENTAS + "/consumos-personal", e.token(), Map.of("empleadoId", anyi,
                "monto", 25, "descripcion", "Blusa", "sedeId", centro)), 201).path("id").asText();
        String url = VENTAS + "/consumos-personal/" + consumo + "/anulacion";

        prohibida(post_(url, delNorte, Map.of("motivo", "Error")));
        JsonNode cargos = exigir(get_("/api/v1/personal/empleados/" + anyi + "/cargos?tipo=CONSUMO", e.token()), 200);
        assertThat(cargos.path("cargos").get(0).path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(exigir(post_(url, e.token(), Map.of("motivo", "Error")), 200).path("estado").asText())
                .isEqualTo("ANULADO");
    }

    @Test
    void repetirLaClaveDeOtraSede() {
        String rosa = cliente(null);
        Map<String, Object> venta = aCuenta(uni, rosa, centro, 30);
        exigir(conClave(VENTAS, e.token(), "v-1", venta), 201);
        exigir(conClave(COBROS, e.token(), "c-1", cobro(rosa, centro, 10)), 201);

        prohibida(conClave(VENTAS, delNorte, "v-1", aCuenta(uni, rosa, norte, 30)));
        prohibida(conClave(COBROS, delNorte, "c-1", cobro(rosa, norte, 10)));
        debe(e.token(), rosa, 20);
        exigir(conClave(VENTAS, e.token(), "v-1", venta), 200);
        exigir(conClave(COBROS, e.token(), "c-1", cobro(rosa, centro, 10)), 200);
    }

    // ---------- Deuda y cobros ----------

    @Test
    void saldoYEstadoDeCuentaDeMisSedes() {
        String rosa = cliente(500);
        String ventaCentro = fiado(rosa, centro, 300);
        String ventaNorte = fiado(rosa, norte, 100);
        debe(e.token(), rosa, 400);
        debe(delNorte, rosa, 100);
        for (String[] caso : new String[][] {{e.token(), "400"}, {delNorte, "100"}}) {
            JsonNode b = exigir(get_("/api/v1/clientes?texto=Rosa", caso[0]), 200);
            assertThat(d(b.get(0).path("saldo"))).isEqualByComparingTo(caso[1]);
        }

        // Un cobro del dueño que paga las dos: NORTE ve solo su parte, y su saldo cuadra.
        String cobro = exigir(post_(COBROS, e.token(), cobro(rosa, norte, 340, documento(rosa, ventaCentro).path("id")
                .asText(), documento(rosa, ventaNorte).path("id").asText())), 201).path("id").asText();
        JsonNode mia = estadoCuenta(delNorte, rosa, "");
        assertThat(mia.path("movimientos")).hasSize(2);
        assertThat(mia.toString()).doesNotContain(ventaCentro);
        assertThat(d(mia.path("cargos"))).isEqualByComparingTo("100");
        assertThat(d(mia.path("abonos"))).isEqualByComparingTo("40");
        assertThat(d(mia.path("saldoFinal"))).isEqualByComparingTo("60");
        assertThat(d(mia.path("saldoActual"))).isEqualByComparingTo("60");
        assertThat(mia.path("pendientes")).hasSize(1);
        JsonNode toda = estadoCuenta(e.token(), rosa, "");
        assertThat(d(toda.path("cargos"))).isEqualByComparingTo("400");
        assertThat(d(toda.path("abonos"))).isEqualByComparingTo("340");
        assertThat(d(toda.path("saldoFinal"))).isEqualByComparingTo("60");

        // El saldo inicial sigue la misma regla.
        String manana = "?desde=" + Fechas.hoy().plusDays(1) + "&hasta=" + Fechas.hoy().plusDays(2);
        assertThat(d(estadoCuenta(delNorte, rosa, manana).path("saldoInicial"))).isEqualByComparingTo("60");

        // El detalle del cobro no dice qué venta de CENTRO pagó, y anularlo exige las dos sedes.
        JsonNode detalle = exigir(get_(COBROS + "/" + cobro, delNorte), 200);
        assertThat(detalle.path("aplicaciones")).hasSize(2);
        assertThat(detalle.toString()).contains(ventaNorte).doesNotContain(ventaCentro)
                .doesNotContain(documento(rosa, ventaCentro).path("id").asText());
        assertThat(d(detalle.path("saldoCliente"))).isEqualByComparingTo("60");
        prohibida(post_(COBROS + "/" + cobro + "/anulacion", delNorte, Map.of("motivo", "Error")));
        debe(e.token(), rosa, 60);
        exigir(post_(COBROS + "/" + cobro + "/anulacion", e.token(), Map.of("motivo", "Error")), 200);
        debe(delNorte, rosa, 100);
    }

    @Test
    void cobrarSoloLaDeudaDeMisSedes() {
        String rosa = cliente(null);
        String docCentro = documento(rosa, fiado(rosa, centro, 300)).path("id").asText();
        String docNorte = documento(rosa, fiado(rosa, norte, 100)).path("id").asText();

        Respuesta excede = post_(COBROS, delNorte, cobro(rosa, norte, 200));
        assertThat(excede.codigo()).isEqualTo("COBRO_EXCEDE_DEUDA");
        assertThat(excede.decimal("deuda")).isEqualByComparingTo("100");
        Respuesta ajeno = post_(COBROS, delNorte, cobro(rosa, norte, 50, docCentro));
        assertThat(ajeno.estado()).isEqualTo(400);
        assertThat(ajeno.cuerpo().toString()).contains("no pertenece al cliente");
        debe(e.token(), rosa, 400);

        // Sin indicar documentos paga el suyo, aunque el de CENTRO sea más antiguo.
        JsonNode suyo = exigir(post_(COBROS, delNorte, cobro(rosa, norte, 70)), 201);
        assertThat(suyo.path("aplicaciones")).hasSize(1);
        assertThat(suyo.path("aplicaciones").get(0).path("documentoId").asText()).isEqualTo(docNorte);
        assertThat(d(suyo.path("saldoCliente"))).isEqualByComparingTo("30");
        debe(e.token(), rosa, 330);

        // Quien tiene todas las sedes cobra toda la deuda, como hoy.
        exigir(post_(COBROS, e.token(), cobro(rosa, centro, 330)), 201);
        debe(e.token(), rosa, 0);
    }

    @Test
    void cobroDeOtraSede() {
        String rosa = cliente(null);
        fiado(rosa, centro, 300);
        String cobro = exigir(post_(COBROS, e.token(), cobro(rosa, centro, 50)), 201).path("id").asText();
        assertThat(get_(COBROS + "/" + cobro, delNorte).estado()).isEqualTo(404);
        prohibida(post_(COBROS + "/" + cobro + "/anulacion", delNorte, Map.of("motivo", "Error")));
        assertThat(exigir(get_(COBROS + "/" + cobro, e.token()), 200).path("estado").asText()).isNotEqualTo("ANULADO");
        debe(e.token(), rosa, 250);
        exigir(post_(COBROS + "/" + cobro + "/anulacion", e.token(), Map.of("motivo", "Error")), 200);
        // Ya anulado, sigue respondiendo por la sede y no por el estado.
        prohibida(post_(COBROS + "/" + cobro + "/anulacion", delNorte, Map.of("motivo", "Error")));
    }

    @Test
    void elLimiteDeCreditoCuentaTodaLaDeuda() {
        String rosa = cliente(500);
        fiado(rosa, centro, 300);
        fiado(rosa, norte, 100);
        Respuesta r = post_(VENTAS, delNorte, aCuenta(uni, rosa, norte, 150));
        assertThat(r.codigo()).isEqualTo("LIMITE_CREDITO");
        assertThat(r.decimal("disponible")).isEqualByComparingTo("100");
        assertThat(r.cuerpo().has("saldo")).isFalse();
        assertThat(post_(VENTAS, e.token(), aCuenta(uni, rosa, norte, 150)).decimal("saldo"))
                .isEqualByComparingTo("400");
        exigir(post_(VENTAS, delNorte, aCuenta(uni, rosa, norte, 100)), 201);
        debe(delNorte, rosa, 200);
    }

    // ---------- Operaciones a la vez ----------

    /** Hace la operación mientras otra tiene bloqueada la fila; la otra confirma sus cambios cuando la ve esperar. */
    private Respuesta mientras(String bloqueo, List<String> cambios, Supplier<Respuesta> operacion) throws Exception {
        try (var c = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", ""); var st = c.createStatement()) {
            c.setAutoCommit(false);
            st.execute(bloqueo + " FOR UPDATE");
            var r = CompletableFuture.supplyAsync(operacion);
            boolean espera = false;
            for (int i = 0; i < 100 && !espera; i++) {
                Thread.sleep(100);
                espera = !filas(baseDe(e.id()), "SELECT 1 FROM pg_stat_activity WHERE datname = current_database() "
                        + "AND wait_event_type = 'Lock'").isEmpty();
            }
            assertThat(espera).as("la operación espera el bloqueo").isTrue();
            for (String s : cambios) st.execute(s);
            c.commit();
            return r.get(30, TimeUnit.SECONDS);
        }
    }

    @Test
    void anularUnCobroMientrasSeRegistraOtro() throws Exception {
        String rosa = cliente(null);
        String venta = fiado(rosa, norte, 100);
        String doc = documento(rosa, venta).path("id").asText();
        String cobro = exigir(post_(COBROS, e.token(), cobro(rosa, norte, 30)), 201).path("id").asText();
        // Otro cobro de 50 termina mientras la anulación espera: 100 - 50 = 50.
        exigir(mientras("SELECT 1 FROM cliente WHERE id = '" + rosa + "'", List.of(
                "UPDATE cliente SET saldo = 20 WHERE id = '" + rosa + "'",
                "UPDATE cuenta_cobrar SET saldo = 20 WHERE id = '" + doc + "'"),
                () -> post_(COBROS + "/" + cobro + "/anulacion", delNorte, Map.of("motivo", "Error"))), 200);
        assertThat(d(documento(rosa, venta).path("saldo"))).isEqualByComparingTo("50");
        debe(e.token(), rosa, 50);
    }

    @Test
    void anularUnaVentaMientrasSeAnulaSuCobro() throws Exception {
        String rosa = cliente(null);
        String venta = fiado(rosa, norte, 100);
        String doc = documento(rosa, venta).path("id").asText();
        String cobro = exigir(post_(COBROS, e.token(), cobro(rosa, norte, 50)), 201).path("id").asText();
        exigir(mientras("SELECT 1 FROM cliente WHERE id = '" + rosa + "'", List.of(
                "UPDATE cliente SET saldo = 100 WHERE id = '" + rosa + "'",
                "UPDATE cuenta_cobrar SET saldo = 100 WHERE id = '" + doc + "'",
                "UPDATE cobro SET estado = 'ANULADO' WHERE id = '" + cobro + "'"),
                () -> post_(VENTAS + "/" + venta + "/anulacion", delNorte, Map.of("motivo", "Error"))), 200);
        debe(e.token(), rosa, 0);
    }

    @Test
    void anularDosVecesALaVezUnConsumo() throws Exception {
        modoVentas("AMBOS");
        String anyi = empleado("Anyi", "40000002");
        String consumo = exigir(post_(VENTAS + "/consumos-personal", e.token(), Map.of("empleadoId", anyi,
                "monto", 25, "descripcion", "Blusa", "sedeId", centro)), 201).path("id").asText();
        Respuesta r = mientras("SELECT 1 FROM consumo_personal WHERE id = '" + consumo + "'", List.of(
                "UPDATE consumo_personal SET estado = 'ANULADO' WHERE id = '" + consumo + "'"),
                () -> post_(VENTAS + "/consumos-personal/" + consumo + "/anulacion", e.token(),
                        Map.of("motivo", "Error")));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(409);
    }

    // ---------- Modo de ventas ----------

    @Test
    void modoDeVentasDeTodaLaEmpresa() {
        String conf = VENTAS + "/configuracion";
        JsonNode antes = exigir(get_(conf, e.token()), 200);
        prohibida(put_(conf, delNorte, Map.of("modo", "AMBOS")));
        prohibida(put_("/api/v1/parametros/MODO_VENTAS", delNorte, Map.of("valor", "AMBOS")));
        prohibida(put_(conf, delNorte, Map.of("modo", "AMBOS", "sedeId", centro)));
        assertThat(exigir(get_(conf, e.token()), 200)).isEqualTo(antes);
        exigir(put_(conf, delNorte, Map.of("modo", "AMBOS", "sedeId", norte)), 200);
        exigir(put_(conf, e.token(), Map.of("modo", "AMBOS")), 200);
    }
}
