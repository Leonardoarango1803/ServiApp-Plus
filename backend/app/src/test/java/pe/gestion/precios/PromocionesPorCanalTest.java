package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.tiendaweb.PruebaTiendaWeb;

/**
 * Cambio promociones-por-canal, tareas 1.1 a 1.4: canal de la venta, promociones y cupones por canal, precio de
 * oferta, horario, cupo con líneas partidas y máximo por pedido, en el mostrador y en la tienda web.
 */
class PromocionesPorCanalTest extends PruebaTiendaWeb {

    private Map<String, Object> carrito(String canal, List<Map<String, Object>> lineas, String cupon) {
        Map<String, Object> c = new HashMap<>(Map.of("lineas", lineas, "entrega", recojo()));
        if (canal != null) c.put("canal", canal);
        if (cupon != null) c.put("cupon", cupon);
        return c;
    }

    private JsonNode calcularCarrito(String canal, List<Map<String, Object>> lineas, String cupon) {
        return exigir(publico(post(pub("/calculo-carrito")), ipAzar(), carrito(canal, lineas, cupon)), 200);
    }

    private BigDecimal cupoRestante(String promocion) {
        return exigir(get_(PROMOCIONES + "/" + promocion, e.token()), 200).path("cupoRestante").decimalValue();
    }

    /** Polo de 40.00 con 20 en stock y la oferta "Relámpago" a 29.90 con los campos indicados. */
    private String[] poloEnOferta(Map<String, Object> campos) {
        String polo = producto("POLO", 20, 40, null, 20);
        Map<String, Object> c = new HashMap<>(Map.of("precioOferta", 29.90, "productos", List.of(polo)));
        c.putAll(campos);
        return new String[] {polo, crearPromocion("Relámpago", "PRECIO_OFERTA", c)};
    }

    @Test
    void validacionesDeLasReglasNuevas() {
        String polo = producto("POLO", 20, 40, null, null);
        Respuesta sinPrecio = post_(PROMOCIONES, e.token(), promocion("Oferta", "PRECIO_OFERTA",
                Map.of("productos", List.of(polo))));
        assertThat(sinPrecio.estado()).isEqualTo(400);
        assertThat(post_(PROMOCIONES, e.token(), promocion("Oferta", "DESCUENTO", Map.of("porcentaje", 10,
                "precioOferta", 30, "productos", List.of(polo)))).estado()).isEqualTo(400);
        assertThat(post_(PROMOCIONES, e.token(), promocion("Al revés", "PRECIO_OFERTA", Map.of("precioOferta", 30,
                "productos", List.of(polo), "horaDesde", "14:00", "horaHasta", "12:00"))).estado()).isEqualTo(400);
        assertThat(post_(PROMOCIONES, e.token(), promocion("Media", "PRECIO_OFERTA", Map.of("precioOferta", 30,
                "productos", List.of(polo), "horaDesde", "14:00"))).estado()).isEqualTo(400);
        assertThat(post_(PROMOCIONES, e.token(), promocion("Canal raro", "PRECIO_OFERTA", Map.of("precioOferta", 30,
                "productos", List.of(polo), "canales", List.of("TELEFONO")))).estado()).isEqualTo(400);
        assertThat(post_(PROMOCIONES, e.token(), promocion("Sin cupo", "PRECIO_OFERTA", Map.of("precioOferta", 30,
                "productos", List.of(polo), "cupo", 0))).estado()).isEqualTo(400);
        assertThat(post_(CUPONES, e.token(), cupon("RARO1", "PORCENTAJE", 10, Map.of("canales", List.of("TV"))))
                .estado()).isEqualTo(400);

        JsonNode creada = exigir(post_(PROMOCIONES, e.token(), promocion("Relámpago", "PRECIO_OFERTA",
                Map.of("precioOferta", 29.90, "productos", List.of(polo), "canales", List.of("whatsapp"),
                        "horaDesde", "12:00", "horaHasta", "14:00", "cupo", 50, "maxPorPedido", 2))), 201);
        assertThat(creada.path("canales").get(0).asText()).isEqualTo("WHATSAPP");
        assertThat(creada.path("precioOferta").decimalValue()).isEqualByComparingTo("29.90");
        assertThat(creada.path("horaHasta").asText()).startsWith("14:00");
        assertThat(creada.path("cupoRestante").decimalValue()).isEqualByComparingTo("50");
        assertThat(creada.path("maxPorPedido").decimalValue()).isEqualByComparingTo("2");
        JsonNode web = exigir(post_(CUPONES, e.token(), cupon("WEB10", "PORCENTAJE", 10,
                Map.of("canales", List.of("WEB")))), 201);
        assertThat(web.path("canales").get(0).asText()).isEqualTo("WEB");
    }

    @Test
    void mostradorConOfertaSoloPorWhatsappYHorario() {
        String polos = categoria("Polos", null);
        String polo = producto("POLO", 20, 40, polos, 20);
        crearPromocion("Martes WhatsApp", "DESCUENTO", Map.of("porcentaje", 20, "categorias", List.of(polos),
                "canales", List.of("WHATSAPP")));
        JsonNode v = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 40)), 201);
        assertThat(v.path("canal").asText()).isEqualTo("MOSTRADOR");
        assertThat(v.path("lineas").get(0).path("origenDescuento").asText()).isEqualTo("NINGUNO");
        assertThat(v.path("total").decimalValue()).isEqualByComparingTo("40");

        // Un horario que ya pasó (o aún no llega) no rige; uno que cubre la hora actual sí.
        String gorra = producto("GORRA", 10, 20, null, 20);
        LocalTime ahora = LocalTime.now(Fechas.ZONA);
        boolean tarde = ahora.getHour() >= 22;
        crearPromocion("Fuera de hora", "DESCUENTO", Map.of("porcentaje", 50, "productos", List.of(gorra),
                "horaDesde", tarde ? "00:00" : LocalTime.of(ahora.getHour() + 1, 0).toString(),
                "horaHasta", tarde ? "01:00" : LocalTime.of(ahora.getHour() + 2, 0).toString()));
        JsonNode fuera = exigir(post_(VENTAS + "/calculo", e.token(), venta(List.of(linea(gorra, 1)), null, null)), 200);
        assertThat(fuera.path("total").decimalValue()).isEqualByComparingTo("20");
        crearPromocion("Todo el día", "DESCUENTO", Map.of("porcentaje", 10, "productos", List.of(gorra),
                "horaDesde", "00:00", "horaHasta", "23:59:59"));
        JsonNode dentro = exigir(post_(VENTAS + "/calculo", e.token(), venta(List.of(linea(gorra, 1)), null, null)), 200);
        assertThat(dentro.path("lineas").get(0).path("promocion").asText()).isEqualTo("Todo el día");

        // Cupón solo web en el mostrador: no aplica, con el motivo CANAL.
        crearCupon("WEB10", "PORCENTAJE", 10, Map.of("canales", List.of("WEB")));
        JsonNode cupon = exigir(post_(VENTAS + "/calculo", e.token(), venta(List.of(linea(polo, 1)), "WEB10", null)),
                200);
        assertThat(cupon.path("cupon").path("aplicado").asBoolean()).isFalse();
        assertThat(cupon.path("cupon").path("motivo").asText()).isEqualTo("CANAL");
    }

    @Test
    void cupoYMaximoEnElMostradorConLineaPartida() {
        String[] p = poloEnOferta(Map.of("cupo", 3, "maxPorPedido", 2));
        String polo = p[0], oferta = p[1];
        // 5 polos: 2 con la oferta (máximo por venta) y 3 al precio normal, en dos líneas.
        JsonNode calculo = exigir(post_(VENTAS + "/calculo", e.token(), venta(List.of(linea(polo, 5)), null, null)), 200);
        assertThat(calculo.path("lineas")).hasSize(2);
        assertThat(calculo.path("total").decimalValue()).isEqualByComparingTo("179.80");
        JsonNode v = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 5)), null, 179.80)), 201);
        assertThat(v.path("lineas")).hasSize(2);
        assertThat(v.path("lineas").get(0).path("cantidad").decimalValue()).isEqualByComparingTo("2");
        assertThat(v.path("lineas").get(0).path("promocion").asText()).isEqualTo("Relámpago");
        assertThat(v.path("lineas").get(1).path("cantidad").decimalValue()).isEqualByComparingTo("3");
        assertThat(v.path("lineas").get(1).path("descuento").decimalValue()).isEqualByComparingTo("0");
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("1");
        // El stock sale completo.
        assertThat(stockTienda(polo)).isEqualByComparingTo("15");

        // Queda 1 del cupo: la siguiente venta de 2 lleva 1 con oferta.
        JsonNode segunda = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 2)), null, 69.90)), 201);
        assertThat(segunda.path("lineas")).hasSize(2);
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("0");
        JsonNode agotada = exigir(post_(VENTAS + "/calculo", e.token(), venta(List.of(linea(polo, 1)), null, null)),
                200);
        assertThat(agotada.path("total").decimalValue()).isEqualByComparingTo("40");

        // Anular la primera venta devuelve sus 2 unidades al cupo.
        exigir(post_(VENTAS + "/" + v.path("id").asText() + "/anulacion", e.token(), Map.of("motivo", "Prueba")), 200);
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("2");

        // Reporte de promociones: unidades con la oferta de las ventas vigentes.
        JsonNode uso = exigir(get_(PROMOCIONES + "/uso", e.token()), 200);
        assertThat(uso.toString()).contains("Relámpago");
    }

    @Test
    void ofertaSoloPorWhatsappConCupoEnLaTiendaWeb() {
        String[] p = poloEnOferta(Map.of("canales", List.of("WHATSAPP"), "cupo", 3, "maxPorPedido", 2));
        String polo = p[0], oferta = p[1];
        tiendaLista(polo);

        assertThat(calcularCarrito("WHATSAPP", List.of(lineaPedido(polo, 2)), null).path("total").decimalValue())
                .isEqualByComparingTo("59.80");
        assertThat(calcularCarrito("WEB", List.of(lineaPedido(polo, 2)), null).path("total").decimalValue())
                .isEqualByComparingTo("80");
        // Sin canal: el primero habilitado en la tienda (WHATSAPP).
        assertThat(calcularCarrito(null, List.of(lineaPedido(polo, 2)), null).path("total").decimalValue())
                .isEqualByComparingTo("59.80");

        JsonNode primero = registrarOk(pedido("WHATSAPP", List.of(lineaPedido(polo, 2)), recojo(), 59.80));
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("1");
        registrarOk(pedido("WEB", List.of(lineaPedido(polo, 1)), recojo(), 40));
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("1");

        // Queda 1: el pedido de 2 lleva 1 a 29.90 y 1 a 40.00, en dos líneas.
        JsonNode tercero = registrarOk(pedido("WHATSAPP", List.of(lineaPedido(polo, 2)), recojo(), 69.90));
        assertThat(tercero.path("pedido").path("lineas")).hasSize(2);
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("0");
        // Un pedido que vio el precio de oferta cuando ya se agotó: precios cambiados.
        Respuesta tarde = registrar(pedido("WHATSAPP", List.of(lineaPedido(polo, 1)), recojo(), 29.90));
        assertThat(tarde.estado()).isEqualTo(409);
        assertThat(tarde.codigo()).isEqualTo("PRECIOS_CAMBIARON");

        // Cancelar el primer pedido libera sus 2 unidades.
        String idPrimero = idPedido(primero.path("numero").asText());
        exigir(post_(PW + "/" + idPrimero + "/cancelacion", e.token(), Map.of("motivo", "Prueba")), 200);
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("2");

        // Entregar el tercero: la venta es del canal WHATSAPP y el cupo pasa a la venta.
        String idTercero = idPedido(tercero.path("numero").asText());
        exigir(post_(PW + "/" + idTercero + "/confirmacion", e.token(), null), 200);
        JsonNode entregado = exigir(post_(PW + "/" + idTercero + "/entrega", e.token(), null), 200);
        String ventaId = entregado.path("ventaId").asText();
        JsonNode venta = exigir(get_(VENTAS + "/" + ventaId, e.token()), 200);
        assertThat(venta.path("canal").asText()).isEqualTo("WHATSAPP");
        assertThat(venta.path("lineas")).hasSize(2);
        assertThat(venta.path("total").decimalValue()).isEqualByComparingTo("69.90");
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("2");
        exigir(post_(VENTAS + "/" + ventaId + "/anulacion", e.token(), Map.of("motivo", "Devolución")), 200);
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("3");

        // Resumen de ventas por canal.
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 40)), 201);
        JsonNode resumen = exigir(get_(VENTAS + "/resumen", e.token()), 200);
        assertThat(resumen.path("porCanal").path("MOSTRADOR").decimalValue()).isEqualByComparingTo("40");
        JsonNode soloWhatsapp = exigir(get_(VENTAS + "/resumen?canal=WHATSAPP", e.token()), 200);
        assertThat(soloWhatsapp.path("total").decimalValue()).isEqualByComparingTo("0");
        assertThat(get_(VENTAS + "/resumen?canal=TV", e.token()).estado()).isEqualTo(400);
    }

    @Test
    void cuponSoloWebEnUnPedidoPorWhatsappYAjusteDelCupo() {
        String[] p = poloEnOferta(Map.of("cupo", 5));
        String polo = p[0], oferta = p[1];
        tiendaLista(polo);
        crearCupon("WEB10", "PORCENTAJE", 10, Map.of("canales", List.of("WEB")));
        JsonNode porWhatsapp = calcularCarrito("WHATSAPP", List.of(lineaPedido(polo, 1)), "WEB10");
        assertThat(porWhatsapp.path("cupon").path("aplicado").asBoolean()).isFalse();
        assertThat(porWhatsapp.path("cupon").path("motivo").asText()).isEqualTo("CANAL");
        Respuesta rechazado = registrar(pedido("WHATSAPP", List.of(lineaPedido(polo, 1)), recojo(), 29.90,
                "cupon", "WEB10"));
        assertThat(rechazado.estado()).isEqualTo(422);
        assertThat(rechazado.codigo()).isEqualTo("CUPON_NO_VALIDO");
        assertThat(rechazado.texto("motivo")).isEqualTo("CANAL");

        // Ajustar un pedido a menos unidades devuelve al cupo la diferencia.
        JsonNode pedido = registrarOk(pedido("WEB", List.of(lineaPedido(polo, 4)), recojo(), 119.60));
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("1");
        String id = idPedido(pedido.path("numero").asText());
        String linea = detalle(id).path("lineas").get(0).path("id").asText();
        exigir(post_(PW + "/" + id + "/ajuste", e.token(), Map.of("motivo", "Solo quedan 3",
                "lineas", List.of(Map.of("lineaId", linea, "cantidad", 3)))), 200);
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("2");
    }

    @Test
    void vencimientoYExpiracionDeLaReservaLiberanElCupo() {
        String[] p = poloEnOferta(Map.of("cupo", 5));
        String polo = p[0], oferta = p[1];
        tiendaLista(polo, "modoReserva", "AL_CONFIRMAR", "horasConfirmar", 2, "horasReserva", 1);
        JsonNode pendiente = registrarOk(pedido("WEB", List.of(lineaPedido(polo, 2)), recojo(), 59.80));
        JsonNode confirmado = registrarOk(pedido("WEB", List.of(lineaPedido(polo, 2)), recojo(), 59.80));
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("1");
        String id = idPedido(confirmado.path("numero").asText());
        exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);

        // El pendiente vence sin confirmar y la reserva del confirmado expira: los dos devuelven su cupo.
        procesarVencimientos(OffsetDateTime.now().plusHours(3));
        assertThat(detalle(idPedido(pendiente.path("numero").asText())).path("estado").asText()).isEqualTo("VENCIDO");
        assertThat(detalle(id).path("reservaVencida").asBoolean()).isTrue();
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("5");

        // Al renovar la reserva, el pedido vuelve a tomar su cupo.
        exigir(post_(PW + "/" + id + "/renovacion-reserva", e.token(), null), 200);
        assertThat(cupoRestante(oferta)).isEqualByComparingTo("3");
    }

    @Test
    void dosPedidosConcurrentesPorLaUltimaUnidadDelCupo() throws Exception {
        String[] p = poloEnOferta(Map.of("cupo", 1));
        String polo = p[0], oferta = p[1];
        tiendaLista(polo);
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            List<Future<Respuesta>> futuros = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Map<String, Object> pedido = pedido("WEB", List.of(lineaPedido(polo, 1)), recojo(), 29.90);
                futuros.add(hilos.submit(() -> {
                    salida.await();
                    return registrar(pedido);
                }));
            }
            salida.countDown();
            List<Integer> estados = new ArrayList<>();
            List<String> codigos = new ArrayList<>();
            for (Future<Respuesta> f : futuros) {
                estados.add(f.get().estado());
                codigos.add(f.get().codigo());
            }
            assertThat(estados).containsExactlyInAnyOrder(201, 409);
            assertThat(codigos).contains("PRECIOS_CAMBIARON");
            assertThat(cupoRestante(oferta)).isEqualByComparingTo("0");
        } finally {
            hilos.shutdownNow();
        }
    }
}
