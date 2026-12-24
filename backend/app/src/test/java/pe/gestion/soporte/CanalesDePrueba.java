package pe.gestion.soporte;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import jakarta.mail.internet.MimeMessage;
import pe.gestion.notificaciones.envios.ClienteWhatsApp;

/**
 * Dobles de los canales de los resúmenes: guardan lo enviado y pueden fallar a pedido. Van en el contexto compartido
 * de todas las pruebas. WhatsApp empieza sin configurar.
 */
@TestConfiguration
public class CanalesDePrueba {

    /** Correo que guarda los mensajes en lugar de enviarlos. */
    public static class CorreoDePrueba extends JavaMailSenderImpl {
        public final List<MimeMessage> enviados = Collections.synchronizedList(new ArrayList<>());
        public final AtomicInteger fallosPendientes = new AtomicInteger();

        @Override
        protected void doSend(MimeMessage[] mensajes, Object[] originales) {
            if (fallosPendientes.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
                throw new MailSendException("SMTP caído (prueba)");
            }
            enviados.addAll(List.of(mensajes));
        }
    }

    /** WhatsApp que guarda el teléfono y los parámetros de la plantilla. */
    public static class WhatsAppDePrueba implements ClienteWhatsApp {
        public record Mensaje(String telefono, List<String> parametros) {}

        public final List<Mensaje> enviados = Collections.synchronizedList(new ArrayList<>());
        public final AtomicInteger fallosPendientes = new AtomicInteger();
        public final AtomicBoolean configurado = new AtomicBoolean(false);

        @Override public boolean configurado() { return configurado.get(); }
        @Override public String numero() { return "+51912345678"; }

        @Override
        public void enviarPlantilla(String telefono, List<String> parametros) {
            if (fallosPendientes.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
                throw new IllegalStateException("WhatsApp respondió 503: servicio no disponible (prueba)");
            }
            enviados.add(new Mensaje(telefono, List.copyOf(parametros)));
        }

        /** Plantilla de cada envío con plantilla propia, en el orden de {@code enviados}. */
        public final List<String> plantillas = Collections.synchronizedList(new ArrayList<>());

        @Override
        public void enviarPlantilla(String plantilla, String telefono, List<String> parametros) {
            enviarPlantilla(telefono, parametros);
            plantillas.add(plantilla);
        }
    }

    @Bean
    CorreoDePrueba correoDePrueba() {
        return new CorreoDePrueba();
    }

    @Bean
    @Primary
    WhatsAppDePrueba whatsAppDePrueba() {
        return new WhatsAppDePrueba();
    }

    /** Correo de la plataforma (invitaciones): guarda los mensajes, separado del correo de los resúmenes. */
    public static class CorreoPlataformaDePrueba implements pe.gestion.compartido.api.CorreoPlataforma {
        public record Mensaje(String para, String asunto, String texto, String html) {}

        public final List<Mensaje> enviados = Collections.synchronizedList(new ArrayList<>());
        public final AtomicBoolean configurado = new AtomicBoolean(true);
        public final AtomicInteger fallosPendientes = new AtomicInteger();

        @Override public boolean configurado() { return configurado.get(); }

        @Override
        public void enviar(String para, String asunto, String texto, String html) {
            if (fallosPendientes.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
                throw new IllegalStateException("SMTP caído (prueba)");
            }
            enviados.add(new Mensaje(para, asunto, texto, html));
        }

        /** Token del último enlace de invitación enviado a ese correo. */
        public String ultimoToken(String para) {
            synchronized (enviados) {
                for (int i = enviados.size() - 1; i >= 0; i--) {
                    Mensaje m = enviados.get(i);
                    if (m.para().equalsIgnoreCase(para)) {
                        java.util.regex.Matcher t = java.util.regex.Pattern.compile("token=([A-Za-z0-9_-]+)")
                                .matcher(m.texto());
                        if (t.find()) return t.group(1);
                    }
                }
            }
            throw new IllegalStateException("No se envió ninguna invitación a " + para);
        }
    }

    @Bean
    @Primary
    CorreoPlataformaDePrueba correoPlataformaDePrueba() {
        return new CorreoPlataformaDePrueba();
    }

    /** Captcha de prueba: "ok" es válido, "caido" simula el servicio caído y lo demás es inválido. */
    public static class CaptchaDePrueba implements pe.gestion.compartido.api.VerificadorCaptcha {
        public final AtomicBoolean configurado = new AtomicBoolean(true);

        @Override public String clavePublica() { return configurado.get() ? "clave-publica-prueba" : null; }

        @Override
        public Resultado verificar(String token, String ip) {
            if (!configurado.get()) return Resultado.NO_CONFIGURADO;
            if ("caido".equals(token)) return Resultado.NO_DISPONIBLE;
            return "ok".equals(token) ? Resultado.VALIDO : Resultado.INVALIDO;
        }
    }

    @Bean
    @Primary
    CaptchaDePrueba captchaDePrueba() {
        return new CaptchaDePrueba();
    }

    /** Notificaciones de la pasarela simulada: se guardan para que la prueba las entregue con MockMvc. */
    public static class NotificacionesDePrueba implements pe.gestion.pagos.pasarelas.PasarelaSimulada.Notificador {
        public record Enviada(String url, java.util.Map<String, String> cabeceras, String cuerpo) {}

        public final List<Enviada> enviadas = Collections.synchronizedList(new ArrayList<>());

        @Override
        public void enviar(String url, java.util.Map<String, String> cabeceras, String cuerpo) {
            enviadas.add(new Enviada(url, cabeceras, cuerpo));
        }
    }

    @Bean
    @Primary
    NotificacionesDePrueba notificacionesDePrueba() {
        return new NotificacionesDePrueba();
    }

    /**
     * Graph API de Meta simulada para la mesa de ayuda. Guarda cada petición; el token {@code "token-malo"} no es
     * válido, {@code rechazosPendientes} hace fallar los próximos envíos con un error de Meta y {@code caido} simula
     * que Meta no responde. Los adjuntos entrantes se registran en {@code medios}.
     */
    public static class MetaDePrueba implements pe.gestion.mesaayuda.canales.ClienteMeta {
        public record Peticion(String metodo, String ruta, String token, String cuerpo) {}

        public record Medio(String mime, byte[] contenido) {}

        public final List<Peticion> peticiones = Collections.synchronizedList(new ArrayList<>());
        public final java.util.Map<String, Medio> medios = new java.util.concurrent.ConcurrentHashMap<>();
        public final AtomicInteger rechazosPendientes = new AtomicInteger();
        public final AtomicBoolean caido = new AtomicBoolean();
        private final AtomicInteger contador = new AtomicInteger();

        public void reiniciar() {
            peticiones.clear();
            medios.clear();
            rechazosPendientes.set(0);
            caido.set(false);
        }

        /** Mensajes enviados (POST .../messages), en orden. */
        public List<Peticion> mensajes() {
            synchronized (peticiones) {
                return peticiones.stream().filter(p -> p.ruta().endsWith("/messages")).toList();
            }
        }

        private void caida() {
            if (caido.get()) {
                throw new pe.gestion.mesaayuda.canales.CanalMensajeria.EnvioRechazado("Meta no respondió (prueba)");
            }
        }

        private static Respuesta tokenInvalido() {
            return new Respuesta(401, "{\"error\":{\"message\":\"Invalid OAuth access token.\",\"code\":190}}");
        }

        @Override
        public Respuesta get(String ruta, String token) {
            caida();
            peticiones.add(new Peticion("GET", ruta, token, null));
            if ("token-malo".equals(token)) return tokenInvalido();
            String id = ruta.substring(1).split("\\?")[0];
            Medio m = medios.get(id);
            if (m != null) {
                return new Respuesta(200, "{\"url\":\"https://lookaside.prueba/" + id + "\",\"mime_type\":\""
                        + m.mime() + "\",\"id\":\"" + id + "\"}");
            }
            if (ruta.contains("fields=")) {
                return new Respuesta(200, "{\"display_phone_number\":\"+51 912 000 111\",\"verified_name\":\"Tienda\"}");
            }
            return new Respuesta(404, "{\"error\":{\"message\":\"Unsupported get request.\",\"code\":100}}");
        }

        @Override
        public Respuesta postJson(String ruta, String token, String json) {
            caida();
            peticiones.add(new Peticion("POST", ruta, token, json));
            if ("token-malo".equals(token)) return tokenInvalido();
            if (rechazosPendientes.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
                return new Respuesta(400, "{\"error\":{\"message\":\"(#131047) Re-engagement message\","
                        + "\"code\":131047}}");
            }
            return new Respuesta(200, "{\"messaging_product\":\"whatsapp\",\"messages\":[{\"id\":\"wamid.prueba-"
                    + contador.incrementAndGet() + "\"}]}");
        }

        @Override
        public Respuesta subir(String ruta, String token, String mime, String nombre, byte[] contenido) {
            caida();
            peticiones.add(new Peticion("SUBIR", ruta, token, mime + "|" + nombre + "|" + contenido.length));
            if ("token-malo".equals(token)) return tokenInvalido();
            return new Respuesta(200, "{\"id\":\"media-subido-" + contador.incrementAndGet() + "\"}");
        }

        @Override
        public byte[] descargar(String url, String token) {
            caida();
            peticiones.add(new Peticion("DESCARGAR", url, token, null));
            String id = url.substring(url.lastIndexOf('/') + 1);
            Medio m = medios.get(id);
            if (m == null) {
                throw new pe.gestion.mesaayuda.canales.CanalMensajeria.EnvioRechazado("Meta respondió 404 (prueba)");
            }
            return m.contenido();
        }
    }

    @Bean
    @Primary
    MetaDePrueba metaDePrueba() {
        return new MetaDePrueba();
    }
}
