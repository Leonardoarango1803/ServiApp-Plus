package pe.gestion.mesaayuda.canales;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import pe.gestion.mesaayuda.datos.MesaAyuda;

/**
 * WhatsApp Cloud de Meta con el número del negocio:
 * <ul>
 *   <li>verificación: {@code GET /{phone-number-id}};</li>
 *   <li>envío: {@code POST /{phone-number-id}/messages} (texto, imagen o documento subido antes con
 *   {@code POST /{phone-number-id}/media}, o plantilla);</li>
 *   <li>descarga: {@code GET /{media-id}} y luego la URL que devuelve, con el token;</li>
 *   <li>firma: {@code X-Hub-Signature-256: sha256=<hex HMAC-SHA256(appSecret, cuerpo)>}.</li>
 * </ul>
 */
@Component
public class WhatsAppCloud implements CanalMensajeria {

    public static final String PHONE_NUMBER_ID = "phoneNumberId";
    public static final String WABA_ID = "wabaId";
    public static final String ACCESS_TOKEN = "accessToken";
    public static final String APP_SECRET = "appSecret";

    private final ClienteMeta meta;
    private final ObjectMapper mapper;

    WhatsAppCloud(ClienteMeta meta, ObjectMapper mapper) {
        this.meta = meta;
        this.mapper = mapper;
    }

    @Override
    public String tipo() {
        return MesaAyuda.WHATSAPP;
    }

    @Override
    public List<String> credenciales() {
        return List.of(PHONE_NUMBER_ID, WABA_ID, ACCESS_TOKEN, APP_SECRET);
    }

    @Override
    public Optional<String> verificar(Map<String, String> cred) {
        ClienteMeta.Respuesta r = meta.get("/" + cred.get(PHONE_NUMBER_ID) + "?fields=display_phone_number,verified_name",
                cred.get(ACCESS_TOKEN));
        return r.ok() ? Optional.empty() : Optional.of(error(r));
    }

    @Override
    public String enviarTexto(Map<String, String> cred, String telefono, String texto) {
        ObjectNode m = base(telefono, "text");
        m.putObject("text").put("preview_url", false).put("body", texto);
        return enviar(cred, m);
    }

    @Override
    public String enviarAdjunto(Map<String, String> cred, String telefono, String tipo, String mime, String nombre,
                                byte[] contenido, String leyenda) {
        ClienteMeta.Respuesta subida = meta.subir("/" + cred.get(PHONE_NUMBER_ID) + "/media", cred.get(ACCESS_TOKEN),
                mime, nombre, contenido);
        if (!subida.ok()) {
            throw new EnvioRechazado(error(subida));
        }
        String mediaId = leer(subida.cuerpo()).path("id").asText(null);
        if (mediaId == null) {
            throw new EnvioRechazado("Meta no devolvió el id del adjunto");
        }
        String clave = MesaAyuda.IMAGEN.equals(tipo) ? "image" : "document";
        ObjectNode m = base(telefono, clave);
        ObjectNode media = m.putObject(clave).put("id", mediaId);
        if (leyenda != null && !leyenda.isBlank()) media.put("caption", leyenda);
        if ("document".equals(clave) && nombre != null) media.put("filename", nombre);
        return enviar(cred, m);
    }

    /**
     * WhatsApp rechaza parámetros de plantilla con saltos de línea, tabulaciones o más de cuatro espacios seguidos: los
     * caracteres de control, los separadores Unicode (U+2028, U+2029, NEL, espacios anchos) y los controles de dirección
     * del texto, y los espacios seguidos, pasan a un solo espacio (cambio proteger-reversion-chat-y-avisos).
     */
    static String limpiar(String p) {
        return p == null ? "" : p.replaceAll("[\\p{Cc}\\p{Z}\\s\\u202A-\\u202E\\u2066-\\u2069]+", " ").trim();
    }

    @Override
    public String enviarPlantilla(Map<String, String> cred, String telefono, String plantilla, String idioma,
                                  List<String> parametros) {
        ObjectNode m = base(telefono, "template");
        ObjectNode t = m.putObject("template").put("name", plantilla);
        t.putObject("language").put("code", idioma);
        if (parametros != null && !parametros.isEmpty()) {
            ArrayNode ps = t.putArray("components").addObject().put("type", "body").putArray("parameters");
            parametros.forEach(p -> ps.addObject().put("type", "text").put("text", limpiar(p)));
        }
        return enviar(cred, m);
    }

    @Override
    public Descarga descargarAdjunto(Map<String, String> cred, String mediaId) {
        ClienteMeta.Respuesta r = meta.get("/" + mediaId, cred.get(ACCESS_TOKEN));
        if (!r.ok()) {
            throw new EnvioRechazado(error(r));
        }
        JsonNode j = leer(r.cuerpo());
        String url = j.path("url").asText(null);
        if (url == null) {
            throw new EnvioRechazado("Meta no devolvió la dirección del adjunto");
        }
        return new Descarga(meta.descargar(url, cred.get(ACCESS_TOKEN)), j.path("mime_type").asText(null));
    }

    @Override
    public boolean verificarFirma(Map<String, String> cred, Map<String, String> cabeceras, String cuerpo) {
        String firma = null;
        for (Map.Entry<String, String> e : cabeceras.entrySet()) {
            if ("x-hub-signature-256".equalsIgnoreCase(e.getKey())) firma = e.getValue();
        }
        String secreto = cred.get(APP_SECRET);
        if (firma == null || !firma.startsWith("sha256=") || secreto == null || cuerpo == null) {
            return false;
        }
        String esperada = "sha256=" + firma(secreto, cuerpo);
        return MessageDigest.isEqual(esperada.getBytes(StandardCharsets.US_ASCII),
                firma.trim().toLowerCase().getBytes(StandardCharsets.US_ASCII));
    }

    /** Firma hexadecimal HMAC-SHA256 del cuerpo con el secreto de la aplicación (también la usan las pruebas). */
    public static String firma(String secreto, String cuerpo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(cuerpo.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public Notificacion interpretar(String cuerpo) {
        List<Entrante> mensajes = new ArrayList<>();
        List<EstadoEntrega> estados = new ArrayList<>();
        JsonNode raiz = leer(cuerpo);
        for (JsonNode entrada : raiz.path("entry")) {
            for (JsonNode cambio : entrada.path("changes")) {
                JsonNode v = cambio.path("value");
                Map<String, String> nombres = new HashMap<>();
                for (JsonNode c : v.path("contacts")) {
                    nombres.put(c.path("wa_id").asText(), c.path("profile").path("name").asText(null));
                }
                for (JsonNode m : v.path("messages")) {
                    mensajes.add(entrante(m, nombres.get(m.path("from").asText())));
                }
                for (JsonNode s : v.path("statuses")) {
                    String estado = switch (s.path("status").asText()) {
                        case "sent" -> MesaAyuda.M_ENVIADO;
                        case "delivered" -> MesaAyuda.M_ENTREGADO;
                        case "read" -> MesaAyuda.M_LEIDO;
                        case "failed" -> MesaAyuda.M_FALLIDO;
                        default -> null;
                    };
                    if (estado == null) continue;
                    String error = null;
                    JsonNode errores = s.path("errors");
                    if (errores.isArray() && !errores.isEmpty()) {
                        JsonNode e = errores.get(0);
                        error = e.path("code").asText("") + " " + e.path("title").asText("")
                                + (e.path("error_data").path("details").isMissingNode() ? ""
                                : ": " + e.path("error_data").path("details").asText());
                    }
                    estados.add(new EstadoEntrega(s.path("id").asText(), estado, recortar(error),
                            momento(s.path("timestamp"))));
                }
            }
        }
        return new Notificacion(mensajes, estados);
    }

    private Entrante entrante(JsonNode m, String nombre) {
        String tipo = m.path("type").asText();
        String telefono = m.path("from").asText();
        String id = m.path("id").asText();
        OffsetDateTime momento = momento(m.path("timestamp"));
        return switch (tipo) {
            case "text" -> new Entrante(id, telefono, nombre, MesaAyuda.TEXTO, m.path("text").path("body").asText(),
                    null, null, null, momento);
            case "image", "audio", "document", "video", "sticker" -> {
                JsonNode media = m.path(tipo);
                String t = switch (tipo) {
                    case "image", "sticker" -> MesaAyuda.IMAGEN;
                    case "audio" -> MesaAyuda.AUDIO;
                    default -> MesaAyuda.DOCUMENTO;
                };
                yield new Entrante(id, telefono, nombre, t, media.path("caption").asText(null),
                        media.path("id").asText(null), media.path("mime_type").asText(null),
                        media.path("filename").asText(null), momento);
            }
            case "location" -> {
                JsonNode l = m.path("location");
                String texto = (l.hasNonNull("name") ? l.path("name").asText() + " — " : "")
                        + (l.hasNonNull("address") ? l.path("address").asText() + " " : "")
                        + "(" + l.path("latitude").asText() + ", " + l.path("longitude").asText() + ")";
                yield new Entrante(id, telefono, nombre, MesaAyuda.UBICACION, texto.trim(), null, null, null, momento);
            }
            case "contacts" -> {
                List<String> partes = new ArrayList<>();
                for (JsonNode c : m.path("contacts")) {
                    StringBuilder sb = new StringBuilder(c.path("name").path("formatted_name").asText(""));
                    for (JsonNode p : c.path("phones")) sb.append(" ").append(p.path("phone").asText());
                    partes.add(sb.toString().trim());
                }
                yield new Entrante(id, telefono, nombre, MesaAyuda.CONTACTO, String.join("; ", partes), null, null,
                        null, momento);
            }
            default -> new Entrante(id, telefono, nombre, MesaAyuda.OTRO,
                    "Mensaje de tipo " + tipo + " no soportado", null, null, null, momento);
        };
    }

    private static OffsetDateTime momento(JsonNode ts) {
        if (ts == null || ts.isMissingNode() || ts.asText().isBlank()) return OffsetDateTime.now();
        try {
            return OffsetDateTime.ofInstant(Instant.ofEpochSecond(Long.parseLong(ts.asText())), ZoneOffset.UTC);
        } catch (NumberFormatException e) {
            return OffsetDateTime.now();
        }
    }

    private ObjectNode base(String telefono, String tipo) {
        ObjectNode m = mapper.createObjectNode();
        m.put("messaging_product", "whatsapp").put("recipient_type", "individual")
                .put("to", telefono.startsWith("+") ? telefono.substring(1) : telefono).put("type", tipo);
        return m;
    }

    private String enviar(Map<String, String> cred, ObjectNode mensaje) {
        ClienteMeta.Respuesta r = meta.postJson("/" + cred.get(PHONE_NUMBER_ID) + "/messages", cred.get(ACCESS_TOKEN),
                mensaje.toString());
        if (!r.ok()) {
            throw new EnvioRechazado(error(r));
        }
        String id = leer(r.cuerpo()).path("messages").path(0).path("id").asText(null);
        if (id == null) {
            throw new EnvioRechazado("Meta no devolvió el id del mensaje");
        }
        return id;
    }

    private String error(ClienteMeta.Respuesta r) {
        JsonNode e = leer(r.cuerpo()).path("error");
        String msg = e.path("message").asText(null);
        return recortar("Meta respondió " + r.estado() + (msg == null ? "" : ": " + msg));
    }

    private JsonNode leer(String json) {
        if (json == null || json.isBlank()) return mapper.createObjectNode();
        try {
            return mapper.readTree(json);
        } catch (Exception e) {
            return mapper.createObjectNode();
        }
    }

    private static String recortar(String s) {
        return s == null || s.length() <= 300 ? s : s.substring(0, 300);
    }
}
