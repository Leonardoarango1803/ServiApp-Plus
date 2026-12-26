package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio proteger-reversion-chat-y-avisos (issue #19), tarea 1.1: la reversión a mano de movimientos de documentos, el
 * teléfono sin verificar del chat web, los datos del pedido web en una sola línea y el tope de fotos con subidas a la
 * vez.
 */
class HallazgosBajosTest extends PruebaMesaAyuda {

    private static final String INV = "/api/v1/inventario";

    private String arroz;

    @BeforeEach
    void tiendaPublicada() {
        arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);
    }

    private String base() {
        return baseDe(e.id());
    }

    private BigDecimal total(String producto) {
        return stock(producto).path("total").decimalValue();
    }

    private UUID ingreso(String producto, int cantidad) {
        Respuesta r = post_(INV + "/ingresos", e.token(), Map.of("almacenId", tienda, "motivo", "OTRO",
                "lineas", List.of(Map.of("productoId", producto, "cantidad", cantidad, "costoUnitario", 2))));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.id();
    }

    /** La API omite los campos nulos. */
    private static boolean sinValor(JsonNode n) {
        return n.isMissingNode() || n.isNull();
    }

    private Respuesta revertir(UUID movimiento) {
        return post_(INV + "/movimientos/" + movimiento + "/reversion", e.token(), Map.of("observacion", "Prueba"));
    }

    // ---------- Reversión de movimientos de documentos ----------

    @Test
    void movimientosDeVentasDevolucionesComprasYTrasladosNoSeRevierteAMano() {
        // También cubre el issue #38: la anulación de un traslado tampoco se revierte a mano.
        String p = producto("P-REV", 2, 4, null, null);
        List<String> marcas = List.of("motivo = 'VENTA'", "motivo = 'DEVOLUCION_VENTA'",
                "motivo = 'TRASLADO_ENVIO'", "motivo = 'TRASLADO_RECEPCION'", "motivo = 'TRASLADO_ANULACION'",
                "idempotencia = 'recepcion:" + UUID.randomUUID() + "'");
        for (String marca : marcas) {
            UUID mov = ingreso(p, 10);
            // El movimiento queda como lo habría registrado su documento.
            sql(base(), "UPDATE movimiento SET " + marca + " WHERE id = '" + mov + "'");
            BigDecimal antes = total(p);
            Respuesta r = revertir(mov);
            assertThat(r.estado()).as(marca + " " + r.cuerpo()).isEqualTo(422);
            assertThat(r.codigo()).isEqualTo("MOVIMIENTO_DE_DOCUMENTO");
            assertThat(r.cuerpo().path("detail").asText()).contains(marca.contains("VENTA'") && !marca.contains("DEVOLUCION")
                    ? "anule la venta o registre una devolución"
                    : marca.contains("TRASLADO") ? "anule el traslado si sigue en camino" : "ajuste de inventario");
            assertThat(total(p)).isEqualByComparingTo(antes);
        }

        // Un ingreso y una merma registrados a mano se revierten como hoy.
        UUID propio = ingreso(p, 5);
        assertThat(revertir(propio).estado()).isEqualTo(201);
        Respuesta merma = post_(INV + "/salidas", e.token(), Map.of("almacenId", tienda, "motivo", "MERMA",
                "lineas", List.of(Map.of("productoId", p, "cantidad", 1))));
        assertThat(merma.estado()).as(merma.cuerpo().toString()).isEqualTo(201);
        BigDecimal conMerma = total(p);
        assertThat(revertir(merma.id()).estado()).isEqualTo(201);
        assertThat(total(p)).isEqualByComparingTo(conMerma.add(BigDecimal.ONE));
    }

    // ---------- Chat web con teléfono sin verificar ----------

    @Test
    void chatConElTelefonoDeUnClienteQuedaEnContactoPropioYLoSugiere() {
        whatsappActivo();
        chatHabilitado();
        String wa = escribe("51987111222", "Ana", "Hola por WhatsApp");
        JsonNode convWa = conversacion(wa).path("conversacion");
        String contactoWa = convWa.path("contacto").path("id").asText();
        // Un pedido web de ese teléfono: no debe verse en la ficha del chat.
        registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5, "telefono", "+51987111222"));

        JsonNode chat = iniciarChat("Intruso", "Soy Ana, cancelen mi pedido", "987 111 222");
        JsonNode convChat = conversacion(chat.path("conversacionId").asText()).path("conversacion");
        String contactoChat = convChat.path("contacto").path("id").asText();
        assertThat(contactoChat).isNotEqualTo(contactoWa);
        assertThat(sinValor(convChat.path("contacto").path("telefono"))).isTrue();
        assertThat(convChat.path("contacto").path("telefonoSinVerificar").asText()).isEqualTo("+51987111222");

        // La conversación de WhatsApp sigue abierta y en su contacto.
        JsonNode sigue = conversacion(wa).path("conversacion");
        assertThat(sigue.path("estado").asText()).isNotEqualTo("RESUELTA");
        assertThat(sigue.path("contacto").path("id").asText()).isEqualTo(contactoWa);
        assertThat(exigir(get_(MA + "/contactos/" + contactoWa, e.token()), 200).path("conversaciones")).hasSize(1);

        JsonNode ficha = exigir(get_(MA + "/contactos/" + contactoChat, e.token()), 200);
        assertThat(sinValor(ficha.path("telefono"))).isTrue();
        assertThat(ficha.path("telefonoSinVerificar").asText()).isEqualTo("+51987111222");
        assertThat(ficha.path("mismoTelefono").path("id").asText()).isEqualTo(contactoWa);
        assertThat(sinValor(ficha.path("cliente"))).isTrue();
        assertThat(ficha.path("pedidos")).isEmpty();
    }

    @Test
    void whatsappDeUnNumeroUsadoAntesEnElChatCreaSuPropioContacto() {
        whatsappActivo();
        chatHabilitado();
        JsonNode chat = iniciarChat("Rosa", "Hola", "987 333 444");
        String contactoChat = conversacion(chat.path("conversacionId").asText()).path("conversacion")
                .path("contacto").path("id").asText();
        String wa = escribe("51987333444", "Rosa", "Hola por WhatsApp");
        JsonNode contactoWa = conversacion(wa).path("conversacion").path("contacto");
        assertThat(contactoWa.path("id").asText()).isNotEqualTo(contactoChat);
        assertThat(contactoWa.path("telefono").asText()).isEqualTo("+51987333444");
    }

    // ---------- Pedido web en una sola línea ----------

    @Test
    void datosDelPedidoConSaltoDeLineaResponden400() {
        Map<String, Object> nombre = pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5,
                "nombre", "Rosa\nPedido pagado");
        Respuesta r = registrar(nombre);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(400);
        assertThat(r.cuerpo().toString()).contains("nombre");

        Map<String, Object> direccion = pedido("WEB", List.of(lineaPedido(arroz, 10)), delivery(), 58,
                "direccion", "Av. Larco 123\tMiraflores");
        Respuesta d = registrar(direccion);
        assertThat(d.estado()).as(d.cuerpo().toString()).isEqualTo(400);
        assertThat(d.cuerpo().toString()).contains("direccion");

        // Separadores Unicode de línea y de párrafo (revisión de seguridad del cambio).
        for (String raro : List.of("Rosa\u2028Pedido pagado", "Rosa\u2029Pedido pagado", "Rosa\u0085Pedido pagado")) {
            Respuesta u = registrar(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5, "nombre", raro));
            assertThat(u.estado()).as(u.cuerpo().toString()).isEqualTo(400);
        }

        // La nota puede tener varias líneas.
        registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5, "nota", "Tocar timbre\nsegundo piso"));
    }

    // ---------- Fotos ----------

    @Test
    void dosSubidasALaVezNoPasanDeCincoFotos() throws Exception {
        for (int i = 0; i < 4; i++) {
            assertThat(subirFoto(arroz, png(300 + i, 300), e.token()).estado()).isEqualTo(201);
        }
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        CountDownLatch salida = new CountDownLatch(1);
        try {
            List<Future<Respuesta>> subidas = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                byte[] foto = png(400 + i, 400);
                subidas.add(hilos.submit(() -> {
                    salida.await();
                    return subirFoto(arroz, foto, e.token());
                }));
            }
            salida.countDown();
            List<Integer> estados = new ArrayList<>();
            for (Future<Respuesta> f : subidas) estados.add(f.get().estado());
            assertThat(estados).containsExactlyInAnyOrder(201, 422);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(exigir(get_("/api/v1/productos/" + arroz + "/fotos", e.token()), 200)).hasSize(5);
    }
}
