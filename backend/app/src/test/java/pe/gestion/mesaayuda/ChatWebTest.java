package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 4.1 y 4.2: chat web de la tienda pública con sus protecciones. */
class ChatWebTest extends PruebaMesaAyuda {

    @BeforeEach
    void tiendaPublicada() {
        tiendaLista(producto("ARROZ", 3, 5, null, 50));
    }

    private static Map<String, Object> inicio(String nombre, String texto, Object... extra) {
        Map<String, Object> d = new HashMap<>(Map.of("nombre", nombre, "texto", texto, "captcha", "ok"));
        for (int i = 0; i < extra.length; i += 2) d.put((String) extra[i], extra[i + 1]);
        return d;
    }

    @Test
    void chatDeshabilitadoRespondeNoDisponible() {
        assertThat(verPublico("").cuerpo().path("chat").asBoolean()).isFalse();
        Respuesta r = iniciarChat(inicio("Ana", "Hola"), UUID.randomUUID().toString(), ipAzar());
        assertThat(r.estado()).isEqualTo(404);
        assertThat(r.codigo()).isEqualTo("CHAT_NO_DISPONIBLE");
        assertThat(mensajesChat("cualquiera", 0).codigo()).isEqualTo("CHAT_NO_DISPONIBLE");

        chatHabilitado();
        assertThat(verPublico("").cuerpo().path("chat").asBoolean()).isTrue();
        // Sin el módulo el chat tampoco está disponible.
        exigir(patch_("/api/v1/modulos/MESA_AYUDA", e.token(), Map.of("activo", false)), 200);
        assertThat(verPublico("").cuerpo().path("chat").asBoolean()).isFalse();
        assertThat(iniciarChat(inicio("Ana", "Hola"), UUID.randomUUID().toString(), ipAzar()).codigo())
                .isEqualTo("CHAT_NO_DISPONIBLE");
    }

    @Test
    void visitanteIniciaConversaYVeLaRespuestaSinNotas() {
        chatHabilitado();
        String clave = UUID.randomUUID().toString();
        String ip = ipAzar();
        JsonNode inicio = exigir(iniciarChat(inicio("Ana", "¿Hacen delivery a Surco?"), clave, ip), 201);
        String token = inicio.path("token").asText();
        assertThat(token).hasSizeGreaterThan(30);
        assertThat(inicio.path("saludo").asText()).isEqualTo("¡Hola! ¿En qué te ayudamos?");
        assertThat(inicio.path("mensajes")).hasSize(1);
        assertThat(inicio.path("mensajes").get(0).path("autor").asText()).isEqualTo("VISITANTE");
        String conv = inicio.path("conversacionId").asText();

        // El token se guarda solo como hash.
        var fila = filas(baseDe(e.id()), "SELECT token_chat_hash, ip_hash FROM conversacion WHERE id = '" + conv + "'")
                .get(0);
        assertThat(fila.get("token_chat_hash").toString()).isNotEqualTo(token).hasSize(64);
        assertThat(fila.get("ip_hash")).isNotNull();

        // La conversación está en la bandeja, del canal CHAT_WEB.
        JsonNode bandeja = exigir(get_(CONV, e.token()), 200).path("conversaciones");
        assertThat(bandeja).hasSize(1);
        assertThat(bandeja.get(0).path("canal").asText()).isEqualTo("CHAT_WEB");
        assertThat(bandeja.get(0).path("contacto").path("nombre").asText()).isEqualTo("Ana");

        Usuario luis = agente("Luis");
        long ultima = inicio.path("mensajes").get(0).path("secuencia").asLong();
        exigir(post_(CONV + "/" + conv + "/notas", luis.token(), Map.of("texto", "Zona de reparto 2")), 201);
        JsonNode respuesta = responder(conv, luis.token(), "texto", "Sí, el envío a Surco cuesta S/ 8");
        assertThat(respuesta.path("estado").asText()).isEqualTo("ENTREGADO");
        assertThat(meta.mensajes()).isEmpty();

        JsonNode nuevos = exigir(mensajesChat(token, ultima), 200);
        assertThat(nuevos.path("mensajes")).hasSize(1);
        JsonNode m = nuevos.path("mensajes").get(0);
        assertThat(m.path("autor").asText()).isEqualTo("TIENDA");
        assertThat(m.path("texto").asText()).isEqualTo("Sí, el envío a Surco cuesta S/ 8");
        assertThat(nuevos.toString()).doesNotContain("Zona de reparto").doesNotContain("Luis");
        assertThat(nuevos.path("ultimaSecuencia").asLong()).isEqualTo(m.path("secuencia").asLong());
        assertThat(salientes(conv).get(0).path("estado").asText()).isEqualTo("LEIDO");

        // El visitante responde: la conversación vuelve a ABIERTA.
        exigir(enviarChat(token, "Perfecto, gracias", ipAzar()), 201);
        assertThat(conversacion(conv).path("conversacion").path("estado").asText()).isEqualTo("ABIERTA");
        assertThat(exigir(mensajesChat(token, m.path("secuencia").asLong()), 200).path("mensajes").get(0)
                .path("autor").asText()).isEqualTo("VISITANTE");

        // La misma clave, desde la misma IP y con los mismos datos, devuelve la misma conversación.
        JsonNode repetido = exigir(iniciarChat(inicio("Ana", "¿Hacen delivery a Surco?"), clave, ip), 201);
        assertThat(repetido.path("conversacionId").asText()).isEqualTo(conv);
        assertThat(exigir(get_(CONV, e.token()), 200).path("conversaciones")).hasSize(1);
    }

    @Test
    void elChatConElTelefonoDeWhatsAppQuedaEnOtroContactoQueLoSugiere() {
        // Cambio proteger-reversion-chat-y-avisos: el teléfono del chat no está verificado y no liga contactos.
        whatsappActivo();
        chatHabilitado();
        String wa = escribe("51987111222", "Ana", "Hola por WhatsApp");
        String contacto = conversacion(wa).path("conversacion").path("contacto").path("id").asText();
        JsonNode chat = iniciarChat("Ana", "Hola por la web", "987 111 222");
        String delChat = conversacion(chat.path("conversacionId").asText()).path("conversacion").path("contacto")
                .path("id").asText();
        assertThat(delChat).isNotEqualTo(contacto);
        assertThat(exigir(get_(MA + "/contactos/" + contacto, e.token()), 200).path("conversaciones")).hasSize(1);
        assertThat(exigir(get_(MA + "/contactos/" + delChat, e.token()), 200).path("mismoTelefono").path("id")
                .asText()).isEqualTo(contacto);
    }

    @Test
    void rafagaCaptchaBloqueoYTokenVencido() {
        chatHabilitado();
        JsonNode chat = iniciarChat("Ana", "Hola", null);
        String token = chat.path("token").asText();
        String ip = ipAzar();
        List<Integer> estados = new ArrayList<>();
        String codigo = null;
        for (int i = 0; i < 30; i++) {
            Respuesta r = enviarChat(token, "Mensaje " + i, ip);
            estados.add(r.estado());
            if (r.estado() == 429) codigo = r.codigo();
        }
        assertThat(estados.stream().filter(s -> s == 201).count()).isEqualTo(10);
        assertThat(estados.stream().filter(s -> s == 429).count()).isEqualTo(20);
        assertThat(codigo).isEqualTo("DEMASIADAS_SOLICITUDES");

        // Captcha inválido, teléfono bloqueado, sin clave y límite de inicios por IP.
        assertThat(iniciarChat(inicio("Luis", "Hola", "captcha", "malo"), UUID.randomUUID().toString(), ipAzar())
                .codigo()).isEqualTo("CAPTCHA_INVALIDO");
        exigir(post_("/api/v1/tienda-web/telefonos-bloqueados", e.token(), Map.of("telefono", "+51987999888",
                "motivo", "Pedidos falsos")), 201);
        Respuesta bloqueado = iniciarChat(inicio("Luis", "Hola", "telefono", "987999888"),
                UUID.randomUUID().toString(), ipAzar());
        assertThat(bloqueado.estado()).isEqualTo(403);
        assertThat(bloqueado.codigo()).isEqualTo("TELEFONO_BLOQUEADO");
        assertThat(iniciarChat(inicio("Luis", "Hola"), null, ipAzar()).estado()).isEqualTo(400);
        String misma = ipAzar();
        List<Integer> inicios = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            inicios.add(iniciarChat(inicio("Visitante " + i, "Hola"), UUID.randomUUID().toString(), misma).estado());
        }
        assertThat(inicios).containsExactly(201, 201, 201, 201, 201, 429);

        // Token inválido o vencido: 404, y el visitante puede iniciar otro chat.
        assertThat(mensajesChat("token-inventado", 0).estado()).isEqualTo(404);
        sqlEmpresa("UPDATE conversacion SET ultima_actividad = now() - interval '31 days' WHERE id = '"
                + chat.path("conversacionId").asText() + "'");
        Respuesta vencido = mensajesChat(token, 0);
        assertThat(vencido.estado()).isEqualTo(404);
        assertThat(vencido.codigo()).isEqualTo("CHAT_NO_ENCONTRADO");
        assertThat(enviarChat(token, "¿Hola?", ipAzar()).estado()).isEqualTo(404);
        JsonNode otro = iniciarChat("Ana", "Vuelvo a escribir", null);
        assertThat(otro.path("conversacionId").asText()).isNotEqualTo(chat.path("conversacionId").asText());
    }
}
