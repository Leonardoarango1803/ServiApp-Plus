package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.mesaayuda.canales.WhatsAppCloud;
import pe.gestion.mesaayuda.servicio.ProcesosAtencion;
import pe.gestion.soporte.CanalesDePrueba;
import pe.gestion.tiendaweb.PruebaTiendaWeb;

/**
 * Base de las pruebas de la mesa de ayuda: WhatsApp conectado con la Graph API simulada, notificaciones firmadas de
 * Meta, usuarios que atienden y chat web de la tienda.
 */
public abstract class PruebaMesaAyuda extends PruebaTiendaWeb {

    protected static final String MA = "/api/v1/mesa-ayuda";
    protected static final String CONV = MA + "/conversaciones";
    protected static final String TK = "/api/v1/tickets";
    protected static final String PHONE_ID = "109876543210";
    protected static final String ACCESS_TOKEN = "EAAGtokenSecretoDePrueba7788";
    protected static final String APP_SECRET = "secretoDeLaAppMeta4455";

    @Autowired
    protected CanalesDePrueba.MetaDePrueba meta;

    @Autowired
    protected ProcesosAtencion procesos;

    /** Token de la dirección del webhook del canal de WhatsApp. */
    protected String webhook;
    protected String canalId;
    private int secuenciaMensaje;

    @BeforeEach
    void prepararMesaAyuda() {
        meta.reiniciar();
        webhook = null;
        canalId = null;
    }

    public record Usuario(String id, String token) {}

    /** Crea un usuario con los permisos indicados y devuelve su id y su token. */
    private int usuariosCreados;

    protected Usuario usuarioCon(String nombre, String... permisos) {
        // El plan de prueba admite 3 usuarios (el administrador y dos más): con más, la empresa pasa al plan PRO.
        if (++usuariosCreados == 3) {
            assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(),
                    Map.of("plan", "PRO")).estado()).isLessThan(300);
        }
        String rol = exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol " + nombre,
                "permisos", Set.of(permisos))), 201).path("id").asText();
        String correo = nombre.toLowerCase() + e.ruc() + "@empresa.test";
        String id = exigir(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre,
                "claveTemporal", CLAVE, "roles", Set.of(rol))), 201).path("id").asText();
        return new Usuario(id, tokenEmpresa(correo, CLAVE, e.id()));
    }

    protected Usuario agente(String nombre) {
        return usuarioCon(nombre, "MESA_AYUDA:ATENDER");
    }

    protected Usuario supervisor(String nombre) {
        return usuarioCon(nombre, "MESA_AYUDA:ATENDER", "MESA_AYUDA:SUPERVISAR");
    }

    // ---------- Canal de WhatsApp ----------

    protected static Map<String, Object> conexion(String accessToken) {
        return Map.of("nombre", "WhatsApp de la tienda", "credenciales", Map.of("phoneNumberId", PHONE_ID,
                "wabaId", "556677889900", "accessToken", accessToken, "appSecret", APP_SECRET));
    }

    /** Conecta y activa el WhatsApp; deja el token del webhook en {@link #webhook}. */
    protected JsonNode whatsappActivo() {
        JsonNode c = exigir(post_(MA + "/canales", e.token(), conexion(ACCESS_TOKEN)), 201);
        canalId = c.path("id").asText();
        String url = c.path("urlWebhook").asText();
        webhook = url.substring(url.lastIndexOf('/') + 1);
        return exigir(patch_(MA + "/canales/" + canalId + "/estado", e.token(), Map.of("activo", true)), 200);
    }

    /** Entrega una notificación firmada de Meta; devuelve el estado HTTP. */
    protected int notificar(String cuerpo) {
        return notificar(cuerpo, "sha256=" + WhatsAppCloud.firma(APP_SECRET, cuerpo));
    }

    protected int notificar(String cuerpo, String firma) {
        try {
            MockHttpServletRequestBuilder b = post("/api/v1/publico/mesa-ayuda/whatsapp/" + webhook)
                    .contentType(MediaType.APPLICATION_JSON).content(cuerpo);
            if (firma != null) b.header("X-Hub-Signature-256", firma);
            MvcResult r = mvc.perform(b).andReturn();
            return r.getResponse().getStatus();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    protected Respuesta desafio(String token, String verificacion, String reto) {
        return ejecutar(get("/api/v1/publico/mesa-ayuda/whatsapp/" + token).param("hub.mode", "subscribe")
                .param("hub.verify_token", verificacion).param("hub.challenge", reto), null, null);
    }

    private static String envoltura(String value) {
        return "{\"object\":\"whatsapp_business_account\",\"entry\":[{\"id\":\"556677889900\",\"changes\":[{"
                + "\"field\":\"messages\",\"value\":{\"messaging_product\":\"whatsapp\",\"metadata\":{"
                + "\"display_phone_number\":\"51912000111\",\"phone_number_id\":\"" + PHONE_ID + "\"}," + value
                + "}}]}]}";
    }

    protected String nuevoWamid() {
        return "wamid.entrante-" + e.ruc() + "-" + (++secuenciaMensaje);
    }

    /** Cuerpo de Meta con un mensaje de texto de {@code waId} (sin +) en el instante dado. */
    protected static String texto(String waId, String nombre, String texto, String wamid, OffsetDateTime momento) {
        return envoltura("\"contacts\":[{\"profile\":{\"name\":\"" + nombre + "\"},\"wa_id\":\"" + waId + "\"}],"
                + "\"messages\":[{\"from\":\"" + waId + "\",\"id\":\"" + wamid + "\",\"timestamp\":\""
                + momento.toEpochSecond() + "\",\"type\":\"text\",\"text\":{\"body\":\"" + texto + "\"}}]");
    }

    protected static String imagen(String waId, String nombre, String mediaId, String wamid, OffsetDateTime momento) {
        return envoltura("\"contacts\":[{\"profile\":{\"name\":\"" + nombre + "\"},\"wa_id\":\"" + waId + "\"}],"
                + "\"messages\":[{\"from\":\"" + waId + "\",\"id\":\"" + wamid + "\",\"timestamp\":\""
                + momento.toEpochSecond() + "\",\"type\":\"image\",\"image\":{\"mime_type\":\"image/jpeg\","
                + "\"sha256\":\"abc\",\"id\":\"" + mediaId + "\",\"caption\":\"Así llegó\"}}]");
    }

    protected static String estado(String wamid, String estado, String waId) {
        String error = "failed".equals(estado) ? ",\"errors\":[{\"code\":131026,\"title\":\"Message undeliverable\"}]"
                : "";
        return envoltura("\"statuses\":[{\"id\":\"" + wamid + "\",\"status\":\"" + estado + "\",\"timestamp\":\""
                + OffsetDateTime.now().toEpochSecond() + "\",\"recipient_id\":\"" + waId + "\"" + error + "}]");
    }

    /** El cliente escribe ahora por WhatsApp; devuelve el id de su conversación viva. */
    protected String escribe(String waId, String nombre, String texto) {
        return escribe(waId, nombre, texto, OffsetDateTime.now());
    }

    protected String escribe(String waId, String nombre, String texto, OffsetDateTime momento) {
        assertThat(notificar(texto(waId, nombre, texto, nuevoWamid(), momento))).isEqualTo(200);
        return conversacionDe("+" + waId);
    }

    /** Id de la conversación no resuelta del teléfono, vista por el administrador. */
    protected String conversacionDe(String telefono) {
        for (JsonNode c : exigir(get_(CONV + "?estado=TODAS", e.token()), 200).path("conversaciones")) {
            if (telefono.equals(c.path("contacto").path("telefono").asText())
                    && !"RESUELTA".equals(c.path("estado").asText())) {
                return c.path("id").asText();
            }
        }
        throw new AssertionError("No hay conversación viva de " + telefono);
    }

    protected JsonNode conversacion(String id) {
        return exigir(get_(CONV + "/" + id, e.token()), 200);
    }

    protected JsonNode conversacion(String id, String token) {
        return exigir(get_(CONV + "/" + id, token), 200);
    }

    protected JsonNode responder(String conversacion, String token, Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return exigir(post_(CONV + "/" + conversacion + "/mensajes", token, m), 201);
    }

    protected Respuesta adjuntar(String conversacion, String token, String nombre, String tipo, byte[] contenido) {
        return ejecutar(multipart(CONV + "/" + conversacion + "/mensajes")
                .file(new MockMultipartFile("archivo", nombre, tipo, contenido)), token, null);
    }

    /** Mensajes salientes (no notas) de la conversación, en orden. */
    protected List<JsonNode> salientes(String conversacion) {
        List<JsonNode> r = new java.util.ArrayList<>();
        conversacion(conversacion).path("mensajes").forEach(m -> {
            if ("SALIENTE".equals(m.path("direccion").asText())) r.add(m);
        });
        return r;
    }

    /** Lo que Meta recibió en el último envío de mensaje. */
    protected JsonNode ultimoEnvio() throws Exception {
        List<CanalesDePrueba.MetaDePrueba.Peticion> ms = meta.mensajes();
        assertThat(ms).isNotEmpty();
        return mapper.readTree(ms.get(ms.size() - 1).cuerpo());
    }

    // ---------- Horario ----------

    /** Horario de 08:00 a 19:00 todos los días. */
    protected void horarioDeTienda() {
        List<Map<String, Object>> tramos = new java.util.ArrayList<>();
        for (int d = 1; d <= 7; d++) tramos.add(Map.of("dia", d, "desde", "08:00", "hasta", "19:00"));
        exigir(put_(MA + "/horario", e.token(), Map.of("tramos", tramos)), 200);
    }

    /** El instante más reciente, antes de ahora, con esa hora de Lima (siempre dentro de las últimas 24 horas). */
    protected static OffsetDateTime ultimaHora(int hora, int minuto) {
        ZonedDateTime ahora = ZonedDateTime.now(Fechas.ZONA);
        ZonedDateTime m = LocalDate.now(Fechas.ZONA).atTime(LocalTime.of(hora, minuto)).atZone(Fechas.ZONA);
        if (m.isAfter(ahora)) m = m.minusDays(1);
        return m.toOffsetDateTime();
    }

    protected ProcesosAtencion.Resultado procesar(OffsetDateTime ahora) {
        return ContextoEmpresa.ejecutarComo(e.id(), () -> procesos.procesar(ahora));
    }

    protected void sqlEmpresa(String sentencia) {
        sql(baseDe(e.id()), sentencia);
    }

    // ---------- Chat web ----------

    protected void chatHabilitado() {
        exigir(patch_(MA + "/configuracion", e.token(), Map.of("chatHabilitado", true,
                "chatSaludo", "¡Hola! ¿En qué te ayudamos?")), 200);
    }

    protected Respuesta iniciarChat(Map<String, Object> datos, String clave, String ip) {
        MockHttpServletRequestBuilder b = post(pub("/chat"));
        if (clave != null) b.header("Idempotency-Key", clave);
        return publico(b, ip, datos);
    }

    protected JsonNode iniciarChat(String nombre, String texto, String telefono) {
        Map<String, Object> d = new HashMap<>(Map.of("nombre", nombre, "texto", texto, "captcha", "ok"));
        if (telefono != null) d.put("telefono", telefono);
        return exigir(iniciarChat(d, UUID.randomUUID().toString(), ipAzar()), 201);
    }

    protected Respuesta enviarChat(String token, String texto, String ip) {
        return publico(post(pub("/chat/mensajes")).header("X-Chat-Token", token), ip, Map.of("texto", texto));
    }

    protected Respuesta mensajesChat(String token, long despuesDe) {
        return publico(get(pub("/chat/mensajes")).param("despuesDe", String.valueOf(despuesDe))
                .header("X-Chat-Token", token), ipAzar(), null);
    }
}
