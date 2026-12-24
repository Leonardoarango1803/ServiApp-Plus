package pe.gestion.pagos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.pagos.pasarelas.PasarelaSimulada;

/**
 * Pago en línea de punta a punta: cuenta de prueba, pedido WEB pagado por notificación, entrega con su venta, pedido
 * expirado, pago tardío sin stock, reembolso parcial, notificación falsificada y conciliación del período.
 */
class PagosEnLineaExtremoAExtremoTest extends PruebaPagos {

    private static final String SIN_HOST = "https://api.plataforma.test";

    /** El cliente abre la página de la pasarela simulada y elige el resultado; devuelve la dirección de retorno. */
    private String pagar(String urlPago, String resultado) throws Exception {
        String ruta = urlPago.replace(SIN_HOST, "");
        assertThat(mvc.perform(get(ruta)).andReturn().getResponse().getStatus()).isEqualTo(200);
        MvcResult r = mvc.perform(post(ruta + "/resultado").param("resultado", resultado)).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(303);
        return r.getResponse().getHeader("Location");
    }

    private Map<String, Object> pedidoEnLinea(String producto, int cantidad, Object total) {
        return pedido("WEB", List.of(lineaPedido(producto, cantidad)), delivery(), total,
                "medioPago", "PAGO_EN_LINEA");
    }

    private JsonNode seguimiento(JsonNode registro) {
        return exigir(verPublico("/pedidos/" + registro.path("numero").asText() + "?codigo="
                + registro.path("codigo").asText()), 200);
    }

    private String idExterno(JsonNode registro) {
        String url = registro.path("pago").path("urlPago").asText();
        return url.substring(url.lastIndexOf('/') + 1);
    }

    private UUID cobroDe(String pedidoId) {
        return UUID.fromString(detalle(pedidoId).path("pago").path("cobroId").asText());
    }

    @Test
    void pedidoWebPagadoEnLineaDeExtremoAExtremo() throws Exception {
        // 20.40 x 3 + 8 de envío = 69.20
        String gaseosa = producto("GASEOSA", 10, new BigDecimal("20.40"), null, 9);
        tiendaLista(gaseosa, "modoReserva", "SIN_RESERVA", "pagoEnLinea", true, "minutosPago", 30);
        whatsapp.configurado.set(true);

        // Sin cuenta activa la tienda no ofrece el pago en línea.
        assertThat(verPublico("").cuerpo().path("pagoEnLinea").path("disponible").asBoolean()).isFalse();
        assertThat(registrar(pedidoEnLinea(gaseosa, 3, "69.20")).codigo()).isEqualTo("PAGO_EN_LINEA_NO_DISPONIBLE");
        assertThat(put_(TW, e.token(), datos("mediosPago", List.of("EFECTIVO", "PAGO_EN_LINEA"))).estado())
                .isEqualTo(400);

        // 1. Cuenta de la pasarela simulada en modo de prueba, verificada y activa: la tienda lo indica.
        cuentaActiva();
        JsonNode publica = exigir(verPublico(""), 200);
        assertThat(publica.path("pagoEnLinea").path("disponible").asBoolean()).isTrue();
        assertThat(publica.path("pagoEnLinea").path("prueba").asBoolean()).isTrue();
        assertThat(configurar("pagoEnLinea", true, "modoReserva", "SIN_RESERVA").path("pagoEnLineaEstado")
                .path("prueba").asBoolean()).isTrue();
        assertThat(registrar(pedido("WHATSAPP", List.of(lineaPedido(gaseosa, 3)), delivery(), "69.20",
                "medioPago", "PAGO_EN_LINEA")).codigo()).isEqualTo("PAGO_EN_LINEA_SOLO_WEB");

        // 2. Pedido A esperando el pago, con reserva aunque la tienda no reserve; no se confirma ni se ajusta.
        JsonNode regA = registrarOk(pedidoEnLinea(gaseosa, 3, "69.20"));
        assertThat(regA.path("pedido").path("estado").asText()).isEqualTo("ESPERANDO_PAGO");
        assertThat(regA.path("pago").path("urlPago").asText()).startsWith(SIN_HOST
                + "/api/v1/publico/pagos/cobros-simulados/");
        assertThat(regA.path("pago").path("prueba").asBoolean()).isTrue();
        OffsetDateTime vence = OffsetDateTime.parse(regA.path("pago").path("venceEn").asText());
        assertThat(vence).isBetween(OffsetDateTime.now().plusMinutes(29), OffsetDateTime.now().plusMinutes(31));
        String idA = idPedido(regA.path("numero").asText());
        JsonNode esperando = detalle(idA);
        assertThat(esperando.path("conReserva").asBoolean()).isTrue();
        assertThat(esperando.path("lineas").get(0).path("disponibleActual").decimalValue()).isEqualByComparingTo("6");
        assertThat(esperando.path("aviso").asText()).isEqualTo("PENDIENTE");
        UUID cobroA = cobroDe(idA);
        assertThat(cobro(cobroA).path("monto").decimalValue()).isEqualByComparingTo("69.20");
        assertThat(post_(PW + "/" + idA + "/confirmacion", e.token(), null).codigo()).isEqualTo("PEDIDO_NO_CONFIRMABLE");
        String lineaA = esperando.path("lineas").get(0).path("id").asText();
        assertThat(post_(PW + "/" + idA + "/ajuste", e.token(), Map.of("motivo", "x",
                "lineas", List.of(Map.of("lineaId", lineaA, "cantidad", 2)))).codigo()).isEqualTo("PEDIDO_NO_AJUSTABLE");

        // El cliente paga; la notificación aprueba el cobro y el pedido queda PAGADO con la reserva extendida.
        String retorno = pagar(regA.path("pago").path("urlPago").asText(), "APROBADO");
        assertThat(entregarUltima()).isEqualTo(200);
        assertThat(estadoCobro(cobroA)).isEqualTo("APROBADO");
        JsonNode pagadoA = detalle(idA);
        assertThat(pagadoA.path("estado").asText()).isEqualTo("PAGADO");
        assertThat(OffsetDateTime.parse(pagadoA.path("reservaVenceEn").asText()))
                .isAfter(OffsetDateTime.now().plusHours(40));
        assertThat(pagadoA.path("aviso").asText()).isEqualTo("ENVIADO");
        assertThat(retorno).contains("/pedidos/" + regA.path("numero").asText() + "/pago?codigo=");
        JsonNode vuelta = exigir(publico(get(retorno), ipAzar(), null), 200);
        assertThat(vuelta.path("estado").asText()).isEqualTo("PAGADO");
        assertThat(vuelta.path("pago").path("estado").asText()).isEqualTo("APROBADO");
        assertThat(vuelta.path("pago").has("urlPago")).isFalse();
        assertThat(seguimiento(regA).path("pagadoEn").isMissingNode()).isFalse();

        // 3. Entrega: el pago en línea va fijo en la venta y no toca el efectivo de la caja.
        String caja = caja("C1");
        String sesion = abrirOk(e.token(), caja, 100);
        assertThat(post_(PW + "/" + idA + "/entrega", e.token(), Map.of("pagos",
                List.of(pago("PAGO_EN_LINEA", "69.20")))).estado()).isEqualTo(400);
        JsonNode entregadoA = exigir(post_(PW + "/" + idA + "/entrega", e.token(), Map.of("cajaId", caja)), 200);
        assertThat(entregadoA.path("estado").asText()).isEqualTo("ENTREGADO");
        String ventaA = entregadoA.path("ventaId").asText();
        JsonNode venta = exigir(get_("/api/v1/ventas/" + ventaA, e.token()), 200);
        assertThat(venta.path("pagos")).hasSize(1);
        assertThat(venta.path("pagos").get(0).path("medioPago").asText()).isEqualTo("PAGO_EN_LINEA");
        assertThat(venta.path("pagos").get(0).path("monto").decimalValue()).isEqualByComparingTo("69.20");
        assertThat(venta.path("pagos").get(0).path("referencia").asText()).isEqualTo(cobroA.toString());
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("100");
        assertThat(stockTienda(gaseosa)).isEqualByComparingTo("6");
        // Una venta a mano no acepta el pago en línea.
        assertThat(vender(e.token(), gaseosa, 1, List.of(pago("PAGO_EN_LINEA", "20.40")), caja).estado())
                .isEqualTo(400);

        // Anular la venta devuelve el stock y avisa que el reembolso va aparte; el cobro sigue aprobado.
        JsonNode anulada = exigir(post_("/api/v1/ventas/" + ventaA + "/anulacion", e.token(),
                Map.of("motivo", "Devolución", "cajaId", caja)), 200);
        assertThat(anulada.path("aviso").asText()).contains("reembolso");
        assertThat(estadoCobro(cobroA)).isEqualTo("APROBADO");
        assertThat(stockTienda(gaseosa)).isEqualByComparingTo("9");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("100");

        // 6. Pedido B pagado; reembolso parcial de 20.00 por una talla faltante: neto 49.20, el saldo se paga aparte.
        JsonNode regB = registrarOk(pedidoEnLinea(gaseosa, 3, "69.20"));
        String idB = idPedido(regB.path("numero").asText());
        UUID cobroB = cobroDe(idB);
        simulada.elegir(idExterno(regB), "APROBADO");
        assertThat(entregarUltima()).isEqualTo(200);
        assertThat(detalle(idB).path("estado").asText()).isEqualTo("PAGADO");
        assertThat(post_(COBROS + "/" + cobroB + "/reembolsos", e.token(), Map.of("monto", 80, "motivo", "x"))
                .codigo()).isEqualTo("REEMBOLSO_EXCEDIDO");
        JsonNode parcial = exigir(post_(COBROS + "/" + cobroB + "/reembolsos", e.token(),
                Map.of("monto", 20, "motivo", "Talla faltante")), 201);
        assertThat(parcial.path("estadoCobro").asText()).isEqualTo("REEMBOLSADO_PARCIAL");
        assertThat(cobro(cobroB).path("neto").decimalValue()).isEqualByComparingTo("49.20");
        assertThat(detalle(idB).path("pago").path("neto").decimalValue()).isEqualByComparingTo("49.20");
        assertThat(post_(PW + "/" + idB + "/entrega", e.token(), Map.of("cajaId", caja)).estado()).isEqualTo(400);
        JsonNode entregadoB = exigir(post_(PW + "/" + idB + "/entrega", e.token(), Map.of("cajaId", caja,
                "pagos", List.of(pago("EFECTIVO", 20)))), 200);
        JsonNode ventaB = exigir(get_("/api/v1/ventas/" + entregadoB.path("ventaId").asText(), e.token()), 200);
        assertThat(ventaB.path("pagos")).hasSize(2);
        assertThat(ventaB.path("pagos").get(0).path("monto").decimalValue()).isEqualByComparingTo("49.20");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("120");
        assertThat(stockTienda(gaseosa)).isEqualByComparingTo("6");

        // 4 y 5. Pedidos C (3) y E (2) sin pagar: el proceso los expira a los 30 minutos y libera la reserva.
        JsonNode regC = registrarOk(pedidoEnLinea(gaseosa, 3, "69.20"));
        JsonNode regE = registrarOk(pedido("WEB", List.of(lineaPedido(gaseosa, 2)), delivery(), "48.80",
                "medioPago", "PAGO_EN_LINEA"));
        String idC = idPedido(regC.path("numero").asText());
        String idE = idPedido(regE.path("numero").asText());
        assertThat(detalle(idE).path("lineas").get(0).path("disponibleActual").decimalValue()).isEqualByComparingTo("1");
        enEmpresa(() -> consulta.procesar(OffsetDateTime.now().plusMinutes(31)));
        assertThat(detalle(idC).path("estado").asText()).isEqualTo("EXPIRADO");
        assertThat(detalle(idE).path("estado").asText()).isEqualTo("EXPIRADO");
        assertThat(detalle(idE).path("conReserva").asBoolean()).isFalse();
        assertThat(seguimiento(regE).path("estado").asText()).isEqualTo("EXPIRADO");
        assertThat(detalle(idE).path("lineas").get(0).path("disponibleActual").decimalValue()).isEqualByComparingTo("6");

        // Otro cliente compra todo el stock en el mostrador; el pago de C se aprueba tarde: PAGADO_SIN_STOCK.
        assertThat(vender(e.token(), gaseosa, 6, List.of(pago("EFECTIVO", "122.40")), caja).estado()).isEqualTo(201);
        simulada.elegir(idExterno(regC), "APROBADO");
        UUID cobroC = cobroDe(idC);
        // 7. Antes, una copia falsificada de esa notificación responde 401 y no cambia nada.
        var enviada = notificaciones.enviadas.get(notificaciones.enviadas.size() - 1);
        assertThat(entregar(enviada.url(), Map.of(PasarelaSimulada.CABECERA_FIRMA, "00ff00ff"), enviada.cuerpo()))
                .isEqualTo(401);
        assertThat(estadoCobro(cobroC)).isEqualTo("EXPIRADO");
        assertThat(detalle(idC).path("estado").asText()).isEqualTo("EXPIRADO");
        assertThat(entregarUltima()).isEqualTo(200);
        assertThat(estadoCobro(cobroC)).isEqualTo("APROBADO");
        assertThat(detalle(idC).path("estado").asText()).isEqualTo("PAGADO_SIN_STOCK");
        boolean enBandeja = false;
        for (JsonNode a : exigir(get_("/api/v1/avisos?fuente=PEDIDO_WEB", e.token()), 200).path("avisos")) {
            if (a.path("titulo").asText().contains(regC.path("numero").asText())) enBandeja = true;
        }
        assertThat(enBandeja).isTrue();

        // Cancelarlo exige REEMBOLSAR y reembolsa el cobro completo por la pasarela.
        String atencion = usuario("Atencionpw", Set.of("TIENDA_WEB:PEDIDOS"));
        assertThat(post_(PW + "/" + idC + "/cancelacion", atencion, Map.of("motivo", "Sin stock")).estado())
                .isEqualTo(403);
        assertThat(detalle(idC).path("estado").asText()).isEqualTo("PAGADO_SIN_STOCK");
        simulada.rechazarReembolsos(true);
        assertThat(post_(PW + "/" + idC + "/cancelacion", e.token(), Map.of("motivo", "Sin stock")).codigo())
                .isEqualTo("REEMBOLSO_RECHAZADO");
        assertThat(detalle(idC).path("estado").asText()).isEqualTo("PAGADO_SIN_STOCK");
        simulada.rechazarReembolsos(false);
        JsonNode cancelado = exigir(post_(PW + "/" + idC + "/cancelacion", e.token(), Map.of("motivo", "Sin stock")), 200);
        assertThat(cancelado.path("estado").asText()).isEqualTo("CANCELADO");
        assertThat(estadoCobro(cobroC)).isEqualTo("REEMBOLSADO");
        assertThat(cobro(cobroC).path("reembolsado").decimalValue()).isEqualByComparingTo("69.20");

        // 8. Conciliación del día: A, B y C cobrados (69.20 c/u, 2.77 de comisión c/u), reembolsos 20.00 + 69.20.
        String hoy = pe.gestion.compartido.tiempo.Fechas.hoy().toString();
        JsonNode conciliacion = exigir(get_(COBROS + "/conciliacion?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        JsonNode totales = conciliacion.path("totales");
        assertThat(totales.path("cobrado").decimalValue()).isEqualByComparingTo("207.60");
        assertThat(totales.path("reembolsado").decimalValue()).isEqualByComparingTo("89.20");
        assertThat(totales.path("comision").decimalValue()).isEqualByComparingTo("8.31");
        assertThat(totales.path("neto").decimalValue()).isEqualByComparingTo("110.09");
    }
}
