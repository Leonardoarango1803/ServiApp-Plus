package pe.gestion.pagos;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.CobrosEnLinea;

/** Cambio no-devolver-dos-veces-un-pago: la pasarela recibe una sola vez cada devolución. */
class ReembolsoUnaVezTest extends PruebaPagos {

    private CobrosEnLinea.CobroCreado aprobado(String referencia) {
        CobrosEnLinea.CobroCreado c = crearCobro(referencia, "100.00", 30);
        simulada.resolver(idExterno(c), "APROBADO", true);
        assertThat(entregarUltima()).isEqualTo(200);
        return c;
    }

    private Respuesta reembolsar(CobrosEnLinea.CobroCreado c, int monto) {
        return post_(COBROS + "/" + c.cobroId() + "/reembolsos", e.token(), Map.of("monto", monto, "motivo", "Falla"));
    }

    @Test
    void respuestaQueNoLlega() {
        cuentaActiva();
        CobrosEnLinea.CobroCreado c = aprobado("UNA-1");
        int antes = simulada.reembolsosPedidos();
        simulada.reembolsarSinResponder(true);
        assertThat(reembolsar(c, 40).codigo()).isEqualTo("REEMBOLSO_PENDIENTE");
        simulada.reembolsarSinResponder(false);
        assertThat(reembolsar(c, 40).codigo()).isEqualTo("REEMBOLSO_PENDIENTE");
        assertThat(simulada.reembolsosPedidos() - antes).isEqualTo(1);
        JsonNode cobro = cobro(c.cobroId());
        assertThat(cobro.path("estado").asText()).isEqualTo("APROBADO");
        assertThat(cobro.path("reembolsos")).singleElement()
                .satisfies(r -> assertThat(r.path("resultado").asText()).isEqualTo("PENDIENTE"));
    }

    @Test
    void dosPersonasALaVez() throws Exception {
        cuentaActiva();
        CobrosEnLinea.CobroCreado c = aprobado("UNA-2");
        int antes = simulada.reembolsosPedidos();
        CountDownLatch juntos = new CountDownLatch(2);
        simulada.alReembolsar(() -> esperar(juntos));
        CompletableFuture<Respuesta> a = CompletableFuture.supplyAsync(() -> reembolsar(c, 40));
        CompletableFuture<Respuesta> b = CompletableFuture.supplyAsync(() -> reembolsar(c, 40));
        assertThat(List.of(a.get(40, TimeUnit.SECONDS).estado(), b.get(40, TimeUnit.SECONDS).estado()))
                .containsExactlyInAnyOrder(201, 409);
        assertThat(simulada.reembolsosPedidos() - antes).isEqualTo(1);
        assertThat(cobro(c.cobroId()).path("reembolsado").decimalValue()).isEqualByComparingTo("40");
    }

    @Test
    void pedidoPagadoSinRespuestaAlCancelar() {
        String gaseosa = producto("GASEOSA", 10, 20, null, 20);
        cuentaActiva();
        tiendaLista(gaseosa, "pagoEnLinea", true);
        String id = pedidoPagado(gaseosa);
        int antes = simulada.reembolsosPedidos();
        simulada.reembolsarSinResponder(true);
        assertThat(post_(PW + "/" + id + "/cancelacion", e.token(), Map.of("motivo", "Sin stock")).codigo())
                .isEqualTo("REEMBOLSO_PENDIENTE");
        simulada.reembolsarSinResponder(false);
        assertThat(post_(PW + "/" + id + "/cancelacion", e.token(), Map.of("motivo", "Sin stock")).codigo())
                .isEqualTo("REEMBOLSO_PENDIENTE");
        assertThat(post_(PW + "/" + id + "/entrega", e.token(), Map.of()).codigo()).isEqualTo("REEMBOLSO_PENDIENTE");
        assertThat(post_(PW + "/" + id + "/renovacion-reserva", e.token(), Map.of()).codigo())
                .isEqualTo("REEMBOLSO_PENDIENTE");
        assertThat(detalle(id).path("estado").asText()).isEqualTo("PAGADO");
        assertThat(simulada.reembolsosPedidos() - antes).isEqualTo(1);
    }

    /** Un pedido pagado que ya se marcó listo también devuelve el dinero al cancelarse, con el mismo permiso. */
    @Test
    void pedidoPagadoYListo() {
        String gaseosa = producto("GASEOSA", 10, 20, null, 20);
        cuentaActiva();
        tiendaLista(gaseosa, "pagoEnLinea", true);
        String id = pedidoPagado(gaseosa);
        exigir(patch_(PW + "/" + id + "/estado", e.token(), Map.of("estado", "LISTO")), 200);
        String atencion = usuario("Atencionls", Set.of("TIENDA_WEB:PEDIDOS"));
        assertThat(post_(PW + "/" + id + "/cancelacion", atencion, Map.of("motivo", "No vino")).estado())
                .isEqualTo(403);
        JsonNode cancelado = exigir(post_(PW + "/" + id + "/cancelacion", e.token(), Map.of("motivo", "No vino")), 200);
        assertThat(cancelado.path("estado").asText()).isEqualTo("CANCELADO");
        assertThat(cancelado.path("pago").path("estado").asText()).isEqualTo("REEMBOLSADO");
        assertThat(cancelado.path("pago").path("reembolsado").decimalValue()).isEqualByComparingTo("68");
    }

    private static void esperar(CountDownLatch juntos) {
        juntos.countDown();
        try {
            juntos.await(4, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
