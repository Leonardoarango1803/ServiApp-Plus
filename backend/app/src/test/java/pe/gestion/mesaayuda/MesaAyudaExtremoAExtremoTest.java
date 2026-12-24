package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.soporte.CanalesDePrueba;

/**
 * Tarea 7.1: un día de atención con un agente y una supervisora, por WhatsApp y por el chat web, con un ticket de
 * reclamo, las métricas y una anonimización.
 */
class MesaAyudaExtremoAExtremoTest extends PruebaMesaAyuda {

    @Test
    void unDiaDeAtencion() throws Exception {
        // Tienda publicada con un pedido web de Rosa.
        String arroz = producto("ARROZ", 3, 5, null, 100);
        tiendaLista(arroz);
        String pedido = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 2)), recojo(), 10,
                "telefono", "+51987222333", "nombre", "Rosa")).path("numero").asText();
        Usuario luis = agente("Luis");
        Usuario sofia = supervisor("Sofia");

        // 1. La administradora conecta y activa el WhatsApp, con horario y mensaje fuera de horario.
        JsonNode canal = whatsappActivo();
        assertThat(canal.path("activo").asBoolean()).isTrue();
        horarioDeTienda();
        exigir(patch_(MA + "/configuracion", e.token(), Map.of("mensajeFuera",
                "Atendemos de 8:00 a 19:00; te respondemos apenas abramos", "chatHabilitado", true)), 200);
        exigir(post_(MA + "/respuestas-rapidas", e.token(), Map.of("atajo", "/gracias",
                "texto", "Gracias {nombre}, tu pedido {pedido} va en camino")), 201);

        // 2. Ana escribe fuera de horario y recibe el mensaje automático.
        String deAna = escribe("51987111222", "Ana", "¿Tienen azúcar rubia?", ultimaHora(20, 30));
        List<JsonNode> automaticos = salientes(deAna);
        assertThat(automaticos).hasSize(1);
        assertThat(automaticos.get(0).path("automatico").asBoolean()).isTrue();
        assertThat(automaticos.get(0).path("estado").asText()).isEqualTo("ENVIADO");

        // 3. Rosa envía su pedido y una foto, en horario.
        String deRosa = escribe("51987222333", "Rosa", "Hola, quiero hacer el pedido " + pedido, ultimaHora(12, 0));
        byte[] foto = new byte[300_000];
        foto[0] = (byte) 0xFF;
        foto[1] = (byte) 0xD8;
        foto[2] = (byte) 0xFF;
        meta.medios.put("media-rosa", new CanalesDePrueba.MetaDePrueba.Medio("image/jpeg", foto));
        assertThat(notificar(imagen("51987222333", "Rosa", "media-rosa", nuevoWamid(), ultimaHora(12, 1))))
                .isEqualTo(200);

        // 4. Luis toma la conversación, ve la ficha y responde con la respuesta rápida; el mensaje llega a LEIDO.
        exigir(post_(CONV + "/" + deRosa + "/asignacion", luis.token(), null), 200);
        JsonNode conv = conversacion(deRosa, luis.token());
        assertThat(conv.path("conversacion").path("pedidoRef").asText()).isEqualTo(pedido);
        assertThat(conv.path("mensajes").get(1).path("adjuntos").get(0).path("estado").asText()).isEqualTo("DESCARGADO");
        String contactoRosa = conv.path("conversacion").path("contacto").path("id").asText();
        JsonNode ficha = exigir(get_(MA + "/contactos/" + contactoRosa, luis.token()), 200);
        assertThat(ficha.path("pedidos").get(0).path("numero").asText()).isEqualTo(pedido);
        JsonNode enviado = responder(deRosa, luis.token(), "respuestaRapida", "/gracias");
        assertThat(ultimoEnvio().path("text").path("body").asText())
                .isEqualTo("Gracias Rosa, tu pedido " + pedido + " va en camino");
        String wamid = filas(baseDe(e.id()), "SELECT id_externo FROM mensaje_atencion WHERE id = '"
                + enviado.path("id").asText() + "'").get(0).get("id_externo").toString();
        assertThat(notificar(estado(wamid, "delivered", "51987222333"))).isEqualTo(200);
        assertThat(notificar(estado(wamid, "read", "51987222333"))).isEqualTo(200);
        assertThat(salientes(deRosa).get(0).path("estado").asText()).isEqualTo("LEIDO");
        assertThat(conversacion(deRosa).path("conversacion").path("estado").asText()).isEqualTo("PENDIENTE");

        // 5. Crea un ticket de reclamo, lo pone en espera y lo resuelve.
        JsonNode ticket = exigir(post_(TK, luis.token(), Map.of("asunto", "Producto llegó dañado",
                "conversacionId", deRosa, "categoria", "RECLAMO", "prioridad", "ALTA",
                "responsableId", luis.id())), 201);
        String tk = ticket.path("id").asText();
        assertThat(ticket.path("numero").asText()).isEqualTo("TK-000001");
        assertThat(ticket.path("pedidoRef").asText()).isEqualTo(pedido);
        exigir(patch_(TK + "/" + tk + "/estado", luis.token(), Map.of("estado", "EN_PROCESO")), 200);
        exigir(patch_(TK + "/" + tk + "/estado", luis.token(), Map.of("estado", "EN_ESPERA")), 200);
        assertThat(exigir(get_(TK + "/" + tk, luis.token()), 200).path("pausado").asBoolean()).isTrue();
        JsonNode resuelto = exigir(patch_(TK + "/" + tk + "/estado", luis.token(), Map.of("estado", "RESUELTO",
                "solucion", "Se envió un reemplazo")), 200);
        assertThat(resuelto.path("cumpleResolucion").asBoolean()).isTrue();
        assertThat(resuelto.path("cumplePrimeraRespuesta").asBoolean()).isTrue();

        // 6. Un visitante conversa por el chat web (fuera de horario recibe además el aviso automático).
        JsonNode chat = iniciarChat("Mario", "¿Hacen delivery a Surco?", null);
        String deMario = chat.path("conversacionId").asText();
        JsonNode inicio = chat.path("mensajes");
        assertThat(inicio.get(0).path("autor").asText()).isEqualTo("VISITANTE");
        long ultima = inicio.get(inicio.size() - 1).path("secuencia").asLong();
        responder(deMario, luis.token(), "texto", "Sí, el envío a Surco cuesta S/ 8");
        JsonNode vistos = exigir(mensajesChat(chat.path("token").asText(), ultima), 200);
        assertThat(vistos.path("mensajes")).hasSize(1);
        assertThat(vistos.path("mensajes").get(0).path("texto").asText()).isEqualTo("Sí, el envío a Surco cuesta S/ 8");
        // Luis ve en su bandeja las sin asignar y las suyas.
        JsonNode bandeja = exigir(get_(CONV + "?estado=TODAS", luis.token()), 200).path("conversaciones");
        assertThat(bandeja).hasSize(3);

        // 7. La supervisora consulta las métricas y anonimiza a Ana.
        LocalDate hoy = LocalDate.now(Fechas.ZONA);
        JsonNode m = exigir(get_(MA + "/metricas?desde=" + hoy.minusDays(1) + "&hasta=" + hoy, sofia.token()), 200);
        assertThat(m.path("conversaciones").path("recibidas").asLong()).isEqualTo(3);
        assertThat(m.path("conversaciones").path("primeraRespuesta").path("cantidad").asLong()).isEqualTo(2);
        assertThat(m.path("mensajes").path("automaticos").asLong()).isBetween(1L, 2L);
        assertThat(m.path("tickets").path("cumplimientoResolucion").decimalValue()).isEqualByComparingTo("100.00");
        String contactoAna = conversacion(deAna).path("conversacion").path("contacto").path("id").asText();
        JsonNode anonimo = exigir(post_(MA + "/contactos/" + contactoAna + "/anonimizacion", sofia.token(), null), 200);
        assertThat(anonimo.path("telefono").isValueNode()).isFalse();
        JsonNode despues = exigir(get_(MA + "/metricas?desde=" + hoy.minusDays(1) + "&hasta=" + hoy, sofia.token()),
                200);
        assertThat(despues.path("conversaciones")).isEqualTo(m.path("conversaciones"));
        assertThat(conversacion(deAna, sofia.token()).toString()).doesNotContain("azúcar");
    }
}
