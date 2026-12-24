package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 1.2 y 2.1 a 2.4: módulo, conexión del WhatsApp, webhook, estados de entrega, ventana y plantillas. */
class CanalesAtencionTest extends PruebaMesaAyuda {

    @Test
    void elModuloLlegaConElPlanYSinElResponde403() {
        assertThat(get_(CONV, e.token()).estado()).isEqualTo(200);
        assertThat(get_(MA + "/configuracion", e.token()).estado()).isEqualTo(200);
        whatsappActivo();

        exigir(patch_("/api/v1/modulos/MESA_AYUDA", e.token(), Map.of("activo", false)), 200);
        assertThat(get_(CONV, e.token()).estado()).isEqualTo(403);
        assertThat(get_(TK, e.token()).estado()).isEqualTo(403);
        // El webhook de una empresa sin el módulo no existe.
        Respuesta r = ejecutar(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/v1/publico/mesa-ayuda/whatsapp/" + webhook)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{}"), null, null);
        assertThat(r.estado()).isEqualTo(404);
        assertThat(r.codigo()).isEqualTo("CANAL_NO_ENCONTRADO");

        // Un usuario sin permisos de la mesa de ayuda tampoco entra con el módulo activo.
        exigir(patch_("/api/v1/modulos/MESA_AYUDA", e.token(), Map.of("activo", true)), 200);
        Usuario cajero = usuarioCon("Cajero", "VENTAS:VER");
        assertThat(get_(CONV, cajero.token()).estado()).isEqualTo(403);
    }

    @Test
    void lasCredencialesNuncaSeDevuelvenCompletas() {
        JsonNode conectado = exigir(post_(MA + "/canales", e.token(), conexion(ACCESS_TOKEN)), 201);
        String id = conectado.path("id").asText();
        assertThat(conectado.path("activo").asBoolean()).isFalse();
        assertThat(conectado.path("urlWebhook").asText()).startsWith("https://api.plataforma.test/api/v1/publico/"
                + "mesa-ayuda/whatsapp/");
        assertThat(conectado.path("tokenVerificacion").asText()).isNotBlank();
        assertThat(conectado.path("credenciales").path("accessToken").asText()).endsWith("7788").startsWith("••••");

        JsonNode activo = exigir(patch_(MA + "/canales/" + id + "/estado", e.token(), Map.of("activo", true)), 200);
        assertThat(activo.path("activo").asBoolean()).isTrue();
        assertThat(activo.path("verificadoEn").isValueNode()).isTrue();
        JsonNode lista = exigir(get_(MA + "/canales", e.token()), 200);
        JsonNode detalle = exigir(get_(MA + "/canales/" + id, e.token()), 200);
        for (JsonNode n : List.of(conectado, activo, lista, detalle)) {
            assertThat(n.toString()).doesNotContain(ACCESS_TOKEN).doesNotContain(APP_SECRET);
        }
        // Meta recibió la verificación con el token completo.
        assertThat(meta.peticiones).anyMatch(p -> p.metodo().equals("GET") && p.ruta().startsWith("/" + PHONE_ID)
                && ACCESS_TOKEN.equals(p.token()));

        // Un segundo WhatsApp no se activa mientras haya uno activo.
        String otro = exigir(post_(MA + "/canales", e.token(), conexion(ACCESS_TOKEN)), 201).path("id").asText();
        Respuesta conflicto = patch_(MA + "/canales/" + otro + "/estado", e.token(), Map.of("activo", true));
        assertThat(conflicto.estado()).isEqualTo(409);
        assertThat(conflicto.codigo()).isEqualTo("CANAL_ACTIVO_EXISTENTE");

        // Credenciales rechazadas por Meta: 422 y el canal queda inactivo con el motivo.
        exigir(patch_(MA + "/canales/" + id + "/estado", e.token(), Map.of("activo", false)), 200);
        String malo = exigir(post_(MA + "/canales", e.token(), conexion("token-malo")), 201).path("id").asText();
        Respuesta rechazo = patch_(MA + "/canales/" + malo + "/estado", e.token(), Map.of("activo", true));
        assertThat(rechazo.estado()).isEqualTo(422);
        assertThat(rechazo.codigo()).isEqualTo("CREDENCIALES_INVALIDAS");
        JsonNode guardado = exigir(get_(MA + "/canales/" + malo, e.token()), 200);
        assertThat(guardado.path("activo").asBoolean()).isFalse();
        assertThat(guardado.path("verificacionError").asText()).contains("401");
        assertThat(guardado.toString()).doesNotContain("token-malo");

        // Reemplazar las credenciales verifica antes de guardar.
        Respuesta reemplazo = put_(MA + "/canales/" + malo + "/credenciales", e.token(),
                Map.of("credenciales", Map.of("phoneNumberId", PHONE_ID, "wabaId", "1", "accessToken", "token-malo",
                        "appSecret", "x")));
        assertThat(reemplazo.estado()).isEqualTo(422);

        // El chat web no se configura como un WhatsApp.
        String chat = null;
        for (JsonNode c : lista) if ("CHAT_WEB".equals(c.path("tipo").asText())) chat = c.path("id").asText();
        assertThat(chat).isNotNull();
        assertThat(post_(MA + "/canales/" + chat + "/verificacion", e.token(), null).codigo())
                .isEqualTo("CANAL_NO_CONFIGURABLE");
    }

    @Test
    void desafioFirmaYMensajeRepetido() {
        JsonNode canal = whatsappActivo();
        String verificacion = canal.path("tokenVerificacion").asText();

        Respuesta ok = desafio(webhook, verificacion, "reto-1234");
        assertThat(ok.estado()).isEqualTo(200);
        assertThat(ok.cuerpo().asText()).isEqualTo("reto-1234");
        assertThat(desafio(webhook, "otro-token", "reto-1234").estado()).isEqualTo(403);
        assertThat(desafio("token-que-no-existe", verificacion, "reto").estado()).isEqualTo(404);

        // Firma inválida: 401 y no se registra nada.
        String cuerpo = texto("51987111222", "Ana", "Hola", nuevoWamid(), OffsetDateTime.now());
        assertThat(notificar(cuerpo, "sha256=" + "0".repeat(64))).isEqualTo(401);
        assertThat(notificar(cuerpo, null)).isEqualTo(401);
        assertThat(exigir(get_(CONV, e.token()), 200).path("conversaciones")).isEmpty();

        // El mismo mensaje dos veces se registra una sola.
        assertThat(notificar(cuerpo)).isEqualTo(200);
        assertThat(notificar(cuerpo)).isEqualTo(200);
        JsonNode conv = conversacion(conversacionDe("+51987111222"));
        assertThat(conv.path("mensajes")).hasSize(1);
        assertThat(conv.path("mensajes").get(0).path("texto").asText()).isEqualTo("Hola");
        assertThat(conv.path("conversacion").path("contacto").path("nombre").asText()).isEqualTo("Ana");
        assertThat(conv.path("conversacion").path("ventanaAbierta").asBoolean()).isTrue();

        // Un canal desactivado acepta la notificación pero no la registra.
        exigir(patch_(MA + "/canales/" + canalId + "/estado", e.token(), Map.of("activo", false)), 200);
        assertThat(notificar(texto("51987111333", "Luis", "Hola", nuevoWamid(), OffsetDateTime.now()))).isEqualTo(200);
        assertThat(exigir(get_(CONV, e.token()), 200).path("conversaciones")).hasSize(1);
    }

    @Test
    void estadosDeEntregaSoloAvanzanYElFallidoGuardaSuError() throws Exception {
        whatsappActivo();
        String conv = escribe("51987111222", "Ana", "¿Tienen stock?");
        JsonNode enviado = responder(conv, e.token(), "texto", "Sí, nos quedan 3");

        // Formato de la petición a Meta.
        JsonNode peticion = ultimoEnvio();
        assertThat(peticion.path("messaging_product").asText()).isEqualTo("whatsapp");
        assertThat(peticion.path("to").asText()).isEqualTo("51987111222");
        assertThat(peticion.path("type").asText()).isEqualTo("text");
        assertThat(peticion.path("text").path("body").asText()).isEqualTo("Sí, nos quedan 3");
        assertThat(meta.mensajes().get(0).token()).isEqualTo(ACCESS_TOKEN);

        JsonNode m = salientes(conv).get(0);
        assertThat(m.path("estado").asText()).isEqualTo("ENVIADO");
        assertThat(m.path("id").asText()).isEqualTo(enviado.path("id").asText());
        String wamid = filas(baseDe(e.id()), "SELECT id_externo FROM mensaje_atencion WHERE id = '"
                + m.path("id").asText() + "'").get(0).get("id_externo").toString();

        assertThat(notificar(estado(wamid, "read", "51987111222"))).isEqualTo(200);
        assertThat(notificar(estado(wamid, "delivered", "51987111222"))).isEqualTo(200);
        assertThat(notificar(estado(wamid, "failed", "51987111222"))).isEqualTo(200);
        assertThat(salientes(conv).get(0).path("estado").asText()).isEqualTo("LEIDO");

        // Un envío rechazado por Meta queda FALLIDO con el error, sin credenciales.
        meta.rechazosPendientes.set(1);
        responder(conv, e.token(), "texto", "¿Lo separo?");
        JsonNode fallido = salientes(conv).get(1);
        assertThat(fallido.path("estado").asText()).isEqualTo("FALLIDO");
        assertThat(fallido.path("error").asText()).contains("131047").doesNotContain(ACCESS_TOKEN);

        // Un estado failed del webhook sobre un ENVIADO lo marca FALLIDO con el error.
        responder(conv, e.token(), "texto", "Avísame");
        String otro = filas(baseDe(e.id()), "SELECT id_externo FROM mensaje_atencion WHERE texto = 'Avísame'").get(0)
                .get("id_externo").toString();
        assertThat(notificar(estado(otro, "failed", "51987111222"))).isEqualTo(200);
        JsonNode ultimo = salientes(conv).get(2);
        assertThat(ultimo.path("estado").asText()).isEqualTo("FALLIDO");
        assertThat(ultimo.path("error").asText()).contains("131026");
    }

    @Test
    void ventanaCerradaSoloAdmitePlantillas() throws Exception {
        whatsappActivo();
        String conv = escribe("51987111222", "Ana", "Hola", OffsetDateTime.now().minusHours(25));
        JsonNode detalle = conversacion(conv);
        assertThat(detalle.path("conversacion").path("ventanaAbierta").asBoolean()).isFalse();

        Respuesta cerrada = post_(CONV + "/" + conv + "/mensajes", e.token(), Map.of("texto", "Hola Ana"));
        assertThat(cerrada.estado()).isEqualTo(422);
        assertThat(cerrada.codigo()).isEqualTo("VENTANA_CERRADA");

        exigir(post_(MA + "/plantillas", e.token(), Map.of("nombre", "seguimiento_pedido", "idioma", "es",
                "parametros", 1, "descripcion", "Hola {{1}}, ¿pudiste revisar tu pedido?")), 201);
        Respuesta sinRegistrar = post_(CONV + "/" + conv + "/mensajes", e.token(), Map.of("plantilla", "otra",
                "parametros", List.of("Ana")));
        assertThat(sinRegistrar.estado()).isEqualTo(400);
        Respuesta cantidad = post_(CONV + "/" + conv + "/mensajes", e.token(), Map.of("plantilla",
                "seguimiento_pedido", "parametros", List.of("Ana", "extra")));
        assertThat(cantidad.estado()).isEqualTo(400);

        JsonNode enviada = responder(conv, e.token(), "plantilla", "seguimiento_pedido", "parametros", List.of("Ana"));
        assertThat(enviada.path("plantilla").asText()).isEqualTo("seguimiento_pedido");
        JsonNode p = ultimoEnvio();
        assertThat(p.path("type").asText()).isEqualTo("template");
        assertThat(p.path("template").path("name").asText()).isEqualTo("seguimiento_pedido");
        assertThat(p.path("template").path("language").path("code").asText()).isEqualTo("es");
        assertThat(p.path("template").path("components").get(0).path("parameters").get(0).path("text").asText())
                .isEqualTo("Ana");
        assertThat(salientes(conv).get(0).path("estado").asText()).isEqualTo("ENVIADO");
    }
}
