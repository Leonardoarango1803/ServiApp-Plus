package pe.gestion.pagos;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.CobrosEnLinea;

/** Cambio no-devolver-dos-veces-un-pago: cómo se resuelve una devolución que la pasarela no confirmó. */
class ReembolsosPendientesTest extends PruebaPagos {

    private static final Map<String, Object> DEVUELTO = Map.of("devuelto", true, "referencia", "OP-778899");
    private static final Map<String, Object> NO_DEVUELTO = Map.of("devuelto", false, "motivo", "No figura en el panel");

    private String cuenta;

    /** Un cobro aprobado de 100 con una devolución de 40 que la pasarela atendió (o no) sin responder. */
    private CobrosEnLinea.CobroCreado pendiente(String referencia, boolean atendida) {
        cuenta = cuentaActiva().path("id").asText();
        CobrosEnLinea.CobroCreado c = crearCobro(referencia, "100.00", 30);
        simulada.resolver(idExterno(c), "APROBADO", true);
        assertThat(entregarUltima()).isEqualTo(200);
        simulada.reembolsarSinResponder(atendida);
        simulada.caida(!atendida);
        assertThat(post_(COBROS + "/" + c.cobroId() + "/reembolsos", e.token(), Map.of("monto", 40, "motivo", "Falla"))
                .codigo()).isEqualTo("REEMBOLSO_PENDIENTE");
        simulada.reembolsarSinResponder(false);
        simulada.caida(false);
        return c;
    }

    private void revisar(int minutosDespues) {
        enEmpresa(() -> {
            reembolsos.revisarPendientes(OffsetDateTime.now().plusMinutes(minutosDespues));
            return null;
        });
    }

    private JsonNode reembolso(CobrosEnLinea.CobroCreado c) {
        JsonNode r = cobro(c.cobroId()).path("reembolsos");
        assertThat(r).hasSize(1);
        return r.get(0);
    }

    private void envejecer(int minutos) throws Exception {
        try (var x = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             var st = x.createStatement()) {
            st.execute("UPDATE reembolso_en_linea SET registrado_en = registrado_en - interval '" + minutos
                    + " minutes'");
        }
    }

    private Respuesta resolver(CobrosEnLinea.CobroCreado c, String token, Map<String, Object> cuerpo) {
        return post_(COBROS + "/" + c.cobroId() + "/reembolsos/" + reembolso(c).path("id").asText() + "/resolucion",
                token, cuerpo);
    }

    @Test
    void laPasarelaLoConfirmaDespues() {
        CobrosEnLinea.CobroCreado c = pendiente("PEN-1", true);
        int pedidos = simulada.reembolsosPedidos();
        revisar(0);
        assertThat(reembolso(c).path("resultado").asText()).as("todavía no pasó un minuto").isEqualTo("PENDIENTE");
        revisar(2);
        revisar(3);
        JsonNode cobro = cobro(c.cobroId());
        assertThat(cobro.path("estado").asText()).isEqualTo("REEMBOLSADO_PARCIAL");
        assertThat(cobro.path("reembolsado").decimalValue()).isEqualByComparingTo("40");
        assertThat(reembolso(c).path("referencia").asText()).startsWith("sim_ref_");
        assertThat(simulada.reembolsosPedidos()).as("pregunta, no lo vuelve a pedir").isEqualTo(pedidos);
        exigir(post_(COBROS + "/" + c.cobroId() + "/reembolsos", e.token(), Map.of("motivo", "El resto")), 201);
        assertThat(estadoCobro(c.cobroId())).isEqualTo("REEMBOLSADO");
    }

    @Test
    void solicitudQueNuncaLlego() {
        CobrosEnLinea.CobroCreado c = pendiente("PEN-2", false);
        revisar(5);
        assertThat(reembolso(c).path("resultado").asText()).as("puede estar en camino").isEqualTo("PENDIENTE");
        revisar(11);
        assertThat(reembolso(c).path("resultado").asText()).isEqualTo("RECHAZADO");
        assertThat(estadoCobro(c.cobroId())).isEqualTo("APROBADO");
        exigir(post_(COBROS + "/" + c.cobroId() + "/reembolsos", e.token(), Map.of("motivo", "Otra vez")), 201);
    }

    @Test
    void cierreAMano() throws Exception {
        CobrosEnLinea.CobroCreado c = pendiente("PEN-3", true);
        simulada.consultarReembolsos(false);
        revisar(30);
        assertThat(resolver(c, e.token(), DEVUELTO).codigo()).as("antes de 10 minutos").isEqualTo("REEMBOLSO_PENDIENTE");
        assertThat(exigir(get_("/api/v1/avisos?fuente=COBRO_EN_LINEA", e.token()), 200).path("avisos")).isEmpty();
        envejecer(11);
        assertThat(exigir(get_("/api/v1/avisos?fuente=COBRO_EN_LINEA", e.token()), 200).path("avisos")).hasSize(1);
        assertThat(delete_(CUENTAS + "/" + cuenta, e.token()).codigo()).isEqualTo("REEMBOLSO_PENDIENTE");
        Map<String, Object> claves = Map.of("clavePublica", CLAVE_PUBLICA, "claveSecreta", "sk_test_otrocomercio");
        assertThat(put_(CUENTAS + "/" + cuenta + "/credenciales", e.token(), Map.of("credenciales", claves)).codigo())
                .isEqualTo("REEMBOLSO_PENDIENTE");
        assertThat(patch_(CUENTAS + "/" + cuenta + "/ambiente", e.token(),
                Map.of("modo", "PRODUCCION", "credenciales", claves)).codigo()).isEqualTo("REEMBOLSO_PENDIENTE");

        String lector = usuario("Lectorre", Set.of("PAGOS_EN_LINEA:VER"));
        assertThat(resolver(c, lector, DEVUELTO).estado()).isEqualTo(403);
        assertThat(resolver(c, e.token(), Map.of("referencia", "x")).estado()).isEqualTo(400);
        assertThat(resolver(c, e.token(), Map.of("devuelto", true)).estado()).isEqualTo(400);
        assertThat(resolver(c, e.token(), Map.of("devuelto", false)).estado()).isEqualTo(400);

        exigir(resolver(c, e.token(), DEVUELTO), 200);
        JsonNode r = reembolso(c);
        assertThat(r.path("resultado").asText()).isEqualTo("EXITOSO");
        assertThat(r.path("referencia").asText()).isEqualTo("OP-778899");
        assertThat(r.path("resueltoPor").asText()).isNotBlank().isNotEqualTo("null");
        assertThat(cobro(c.cobroId()).path("reembolsado").decimalValue()).isEqualByComparingTo("40");
        assertThat(resolver(c, e.token(), DEVUELTO).codigo()).isEqualTo("REEMBOLSO_CERRADO");
        assertThat(exigir(get_("/api/v1/avisos?fuente=COBRO_EN_LINEA", e.token()), 200).path("avisos")).isEmpty();
    }

    @Test
    void cierreAManoComoNoDevuelto() throws Exception {
        CobrosEnLinea.CobroCreado c = pendiente("PEN-4", false);
        simulada.consultarReembolsos(false);
        envejecer(11);
        exigir(resolver(c, e.token(), NO_DEVUELTO), 200);
        assertThat(reembolso(c).path("resultado").asText()).isEqualTo("RECHAZADO");
        assertThat(reembolso(c).path("error").asText()).contains("No figura en el panel");
        assertThat(estadoCobro(c.cobroId())).isEqualTo("APROBADO");
    }

    /** Con la pasarela caída no se puede asegurar que no devolvió. */
    @Test
    void noDevueltoConLaPasarelaCaida() throws Exception {
        CobrosEnLinea.CobroCreado c = pendiente("PEN-7", true);
        envejecer(11);
        simulada.caida(true);
        assertThat(resolver(c, e.token(), NO_DEVUELTO).codigo()).isEqualTo("PASARELA_NO_DISPONIBLE");
        simulada.caida(false);
        revisar(0);
        assertThat(reembolso(c).path("resultado").asText()).isEqualTo("EXITOSO");
    }

    @Test
    void laPasarelaLoRechazoSinQueLlegaraSuRespuesta() throws Exception {
        simulada.rechazarReembolsos(true);
        CobrosEnLinea.CobroCreado c = pendiente("PEN-8", true);
        envejecer(11);
        assertThat(resolver(c, e.token(), DEVUELTO).codigo()).isEqualTo("REEMBOLSO_RECHAZADO");
        assertThat(reembolso(c).path("resultado").asText()).isEqualTo("RECHAZADO");
        assertThat(estadoCobro(c.cobroId())).isEqualTo("APROBADO");
    }

    /** Un pedido sin pagar se rechaza sin esperar su cobro, que puede estar cambiando a la vez. */
    @Test
    void cancelarSinPagarNoTocaElCobro() throws Exception {
        String gaseosa = producto("GASEOSA", 10, 20, null, 20);
        cuentaActiva();
        tiendaLista(gaseosa, "pagoEnLinea", true);
        JsonNode registro = registrarOk(pedido("WEB", List.of(lineaPedido(gaseosa, 3)), delivery(), 68,
                "medioPago", "PAGO_EN_LINEA"));
        String id = idPedido(registro.path("numero").asText());
        String cobro = detalle(id).path("pago").path("cobroId").asText();
        try (var x = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             var st = x.createStatement()) {
            x.setAutoCommit(false);
            st.execute("SELECT 1 FROM cobro_en_linea WHERE id = '" + cobro + "' FOR UPDATE");
            assertThat(CompletableFuture.supplyAsync(() -> post_(PW + "/" + id + "/cancelacion", e.token(),
                    Map.of("motivo", "x"))).get(8, TimeUnit.SECONDS).codigo()).isEqualTo("PEDIDO_NO_CANCELABLE");
        }
    }

    @Test
    void siLaPasarelaDiceQueLoDevolvioValeEso() throws Exception {
        CobrosEnLinea.CobroCreado c = pendiente("PEN-5", true);
        envejecer(11);
        exigir(resolver(c, e.token(), NO_DEVUELTO), 200);
        assertThat(reembolso(c).path("resultado").asText()).isEqualTo("EXITOSO");
        assertThat(cobro(c.cobroId()).path("reembolsado").decimalValue()).isEqualByComparingTo("40");
    }

    @Test
    void cierreAManoYAutomaticoALaVez() throws Exception {
        CobrosEnLinea.CobroCreado c = pendiente("PEN-6", true);
        envejecer(11);
        List<CompletableFuture<Void>> juntos = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            juntos.add(CompletableFuture.runAsync(() -> revisar(0)));
            juntos.add(CompletableFuture.runAsync(() -> resolver(c, e.token(), DEVUELTO)));
        }
        for (CompletableFuture<Void> f : juntos) f.get(40, TimeUnit.SECONDS);
        assertThat(cobro(c.cobroId()).path("reembolsado").decimalValue()).isEqualByComparingTo("40");
        assertThat(reembolso(c).path("resultado").asText()).isEqualTo("EXITOSO");
    }

    @Test
    void pedidoSeCancelaCuandoSeConfirma() {
        String gaseosa = producto("GASEOSA", 10, 20, null, 20);
        cuentaActiva();
        tiendaLista(gaseosa, "pagoEnLinea", true);
        String id = pedidoPagado(gaseosa);
        simulada.reembolsarSinResponder(true);
        assertThat(post_(PW + "/" + id + "/cancelacion", e.token(), Map.of("motivo", "Sin stock")).codigo())
                .isEqualTo("REEMBOLSO_PENDIENTE");
        simulada.reembolsarSinResponder(false);
        int pedidos = simulada.reembolsosPedidos();
        revisar(2);
        assertThat(detalle(id).path("estado").asText()).isEqualTo("PAGADO");
        assertThat(exigir(post_(PW + "/" + id + "/cancelacion", e.token(), Map.of("motivo", "Sin stock")), 200)
                .path("estado").asText()).isEqualTo("CANCELADO");
        assertThat(simulada.reembolsosPedidos()).isEqualTo(pedidos);
    }
}
