package pe.gestion.pagos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.benmanes.caffeine.cache.Ticker;

import pe.gestion.tiendaweb.servicio.PedidosPublicosServicio;

/**
 * Cambio corregir-hallazgos-bajos-seguridad, tarea 7.4: el retorno del cliente consulta a la pasarela a lo sumo una vez
 * cada 30 segundos por cobro. La pasarela simulada aprueba el cobro sin notificar, así que solo una consulta a la
 * pasarela puede mostrar el pago aprobado: mientras el retorno responde el estado anterior, no la consultó.
 */
class RetornoPagoEsperaTest extends PruebaPagos {

    @Autowired
    PedidosPublicosServicio pedidosPublicos;

    /** Tiempo simulado que se suma al reloj de la espera del retorno. */
    private final AtomicLong adelanto = new AtomicLong();

    private void reloj(Ticker t) {
        Object servicio = AopTestUtils.getUltimateTargetObject(pedidosPublicos);
        ReflectionTestUtils.setField(servicio, "reloj", t);
    }

    @BeforeEach
    void relojSimulado() {
        adelanto.set(0);
        reloj(() -> System.nanoTime() + adelanto.get());
    }

    @AfterEach
    void relojReal() {
        reloj(Ticker.systemTicker());
    }

    @Test
    void retornosRepetidosConsultanUnaVezCadaTreintaSegundos() {
        // 20.40 x 3 + 8 de envío = 69.20
        String gaseosa = producto("GASEOSA", 10, new BigDecimal("20.40"), null, 9);
        tiendaLista(gaseosa, "modoReserva", "SIN_RESERVA", "pagoEnLinea", true, "minutosPago", 30);
        cuentaActiva();
        configurar("pagoEnLinea", true, "modoReserva", "SIN_RESERVA", "minutosPago", 30);
        JsonNode reg = registrarOk(pedido("WEB", List.of(lineaPedido(gaseosa, 3)), delivery(), "69.20",
                "medioPago", "PAGO_EN_LINEA"));
        assertThat(reg.path("pedido").path("estado").asText()).isEqualTo("ESPERANDO_PAGO");
        String url = reg.path("pago").path("urlPago").asText();
        String idExterno = url.substring(url.lastIndexOf('/') + 1);
        UUID cobroId = UUID.fromString(detalle(idPedido(reg.path("numero").asText())).path("pago").path("cobroId")
                .asText());
        String retorno = pub("/pedidos/" + reg.path("numero").asText() + "/pago?codigo=" + reg.path("codigo").asText());

        // Primer retorno: consulta a la pasarela, que todavía no tiene el pago.
        JsonNode primero = exigir(publico(get(retorno), ipAzar(), null), 200);
        assertThat(primero.path("estado").asText()).isEqualTo("ESPERANDO_PAGO");
        String estadoConocido = primero.path("pago").path("estado").asText();
        assertThat(estadoConocido).isNotEqualTo("APROBADO");

        // La pasarela aprueba el cobro sin notificar. Los 19 retornos siguientes, dentro de los 30 segundos, no la
        // consultan: responden el estado del cobro que ya se conoce.
        simulada.resolver(idExterno, "APROBADO", false);
        for (int i = 0; i < 19; i++) {
            adelanto.addAndGet(Duration.ofMillis(500).toNanos());
            JsonNode r = exigir(publico(get(retorno), ipAzar(), null), 200);
            assertThat(r.path("estado").asText()).as("retorno %d", i + 2).isEqualTo("ESPERANDO_PAGO");
            assertThat(r.path("pago").path("estado").asText()).as("retorno %d", i + 2).isEqualTo(estadoConocido);
        }
        assertThat(estadoCobro(cobroId)).isEqualTo(estadoConocido);

        // 31 segundos después de la primera consulta, el retorno vuelve a consultar y aplica el pago aprobado.
        adelanto.set(Duration.ofSeconds(31).toNanos());
        JsonNode despues = exigir(publico(get(retorno), ipAzar(), null), 200);
        assertThat(despues.path("estado").asText()).isEqualTo("PAGADO");
        assertThat(despues.path("pago").path("estado").asText()).isEqualTo("APROBADO");
        assertThat(estadoCobro(cobroId)).isEqualTo("APROBADO");
    }
}
