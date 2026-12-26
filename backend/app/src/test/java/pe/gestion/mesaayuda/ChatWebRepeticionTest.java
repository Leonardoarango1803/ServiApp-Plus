package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio atar-chat-web-al-visitante (issue #17), tarea 1.1: repetir el {@code Idempotency-Key} del inicio del chat
 * devuelve un token nuevo solo al visitante que lo creó, dentro de los 10 minutos, desde la misma IP y con el mismo
 * nombre, teléfono y primer mensaje. Si no, 409 {@code CONFLICTO} sin historial ni token, y el token del visitante
 * sigue sirviendo.
 */
class ChatWebRepeticionTest extends PruebaMesaAyuda {

    private static final String TEXTO = "¿Hacen delivery a Surco?";

    @BeforeEach
    void tiendaConChat() {
        tiendaLista(producto("ARROZ", 3, 5, null, 50));
        chatHabilitado();
    }

    private static Map<String, Object> datos(String nombre, String telefono, String texto) {
        Map<String, Object> d = new HashMap<>(Map.of("nombre", nombre, "texto", texto, "captcha", "ok"));
        if (telefono != null) d.put("telefono", telefono);
        return d;
    }

    private void rechazada(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("CONFLICTO");
        assertThat(r.cuerpo().has("token")).isFalse();
        assertThat(r.cuerpo().has("mensajes")).isFalse();
        assertThat(r.cuerpo().toString()).doesNotContain(TEXTO);
    }

    private void sigueSirviendo(String token) {
        assertThat(exigir(mensajesChat(token, 0), 200).path("mensajes").get(0).path("texto").asText())
                .isEqualTo(TEXTO);
    }

    @Test
    void reintentoDelMismoVisitanteRecibeLaMismaConversacionConTokenNuevo() {
        String clave = UUID.randomUUID().toString();
        String ip = ipAzar();
        JsonNode primero = exigir(iniciarChat(datos("Ana", "987 654 321", TEXTO), clave, ip), 201);
        String conv = primero.path("conversacionId").asText();

        // La huella se guarda como hash, sin los datos en claro.
        Object huella = filas(baseDe(e.id()), "SELECT huella_inicio FROM conversacion WHERE id = '" + conv + "'")
                .get(0).get("huella_inicio");
        assertThat(huella).isNotNull();
        assertThat(huella.toString()).hasSize(64).doesNotContain("Ana").doesNotContain("987654321");

        // El mismo visitante reintenta: el teléfono normalizado y los espacios del nombre no cuentan.
        JsonNode repetido = exigir(iniciarChat(datos(" Ana ", "+51 987654321", TEXTO), clave, ip), 201);
        assertThat(repetido.path("conversacionId").asText()).isEqualTo(conv);
        String token = repetido.path("token").asText();
        assertThat(token).isNotEqualTo(primero.path("token").asText());
        assertThat(mensajesChat(primero.path("token").asText(), 0).estado()).isEqualTo(404);
        sigueSirviendo(token);
    }

    @Test
    void otraPersonaConLaClaveRecibe409YElVisitanteSigue() {
        String clave = UUID.randomUUID().toString();
        String ip = ipAzar();
        String token = exigir(iniciarChat(datos("Ana", "987654321", TEXTO), clave, ip), 201).path("token").asText();

        rechazada(iniciarChat(datos("Ana", "987654321", TEXTO), clave, ipAzar()));
        rechazada(iniciarChat(datos("Luis", "987654321", TEXTO), clave, ip));
        rechazada(iniciarChat(datos("Ana", "912345678", TEXTO), clave, ip));
        rechazada(iniciarChat(datos("Ana", "987654321", "Hola"), clave, ip));

        sigueSirviendo(token);
        assertThat(exigir(get_(CONV, e.token()), 200).path("conversaciones")).hasSize(1);
    }

    @Test
    void repeticionDespuesDeDiezMinutosRecibe409() {
        String clave = UUID.randomUUID().toString();
        String ip = ipAzar();
        JsonNode primero = exigir(iniciarChat(datos("Ana", null, TEXTO), clave, ip), 201);
        sql(baseDe(e.id()), "UPDATE conversacion SET creado_en = now() - INTERVAL '11 minutes' WHERE id = '"
                + primero.path("conversacionId").asText() + "'");

        rechazada(iniciarChat(datos("Ana", null, TEXTO), clave, ip));
        sigueSirviendo(primero.path("token").asText());
    }

    @Test
    void chatDeAntesDelCambioNoSeRepite() {
        String clave = UUID.randomUUID().toString();
        String ip = ipAzar();
        JsonNode primero = exigir(iniciarChat(datos("Ana", null, TEXTO), clave, ip), 201);
        sql(baseDe(e.id()), "UPDATE conversacion SET huella_inicio = NULL WHERE id = '"
                + primero.path("conversacionId").asText() + "'");

        rechazada(iniciarChat(datos("Ana", null, TEXTO), clave, ip));
        sigueSirviendo(primero.path("token").asText());
    }
}
