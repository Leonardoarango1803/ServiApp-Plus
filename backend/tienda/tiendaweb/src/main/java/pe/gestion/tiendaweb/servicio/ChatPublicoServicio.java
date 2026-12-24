package pe.gestion.tiendaweb.servicio;

import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import pe.gestion.compartido.api.ChatAtencion;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.TelefonoBloqueadoRepositorio;
import pe.gestion.tiendaweb.proteccion.Huellas;
import pe.gestion.tiendaweb.proteccion.LimitadorPublico;
import pe.gestion.tiendaweb.proteccion.Rechazos;
import pe.gestion.compartido.api.VerificadorCaptcha;

/**
 * Chat web de la tienda pública, sobre {@link ChatAtencion} de la mesa de ayuda, con las protecciones de la tienda:
 * captcha al iniciar, {@code Idempotency-Key}, límites por IP para iniciar y para enviar, límite por conversación y
 * minuto, y teléfonos bloqueados. Sin el chat disponible responde 404 {@code CHAT_NO_DISPONIBLE}.
 */
@Service
public class ChatPublicoServicio {

    public record Inicio(String nombre, String telefono, String texto, String captcha, String sitioWeb) {}

    public record Envio(String texto) {}

    private final ObjectProvider<ChatAtencion> chat;
    private final LimitadorPublico limitador;
    private final VerificadorCaptcha captcha;
    private final Rechazos rechazos;
    private final Huellas huellas;
    private final TelefonoBloqueadoRepositorio bloqueados;
    private final Parametros parametros;

    ChatPublicoServicio(ObjectProvider<ChatAtencion> chat, LimitadorPublico limitador, VerificadorCaptcha captcha,
                        Rechazos rechazos, Huellas huellas, TelefonoBloqueadoRepositorio bloqueados,
                        Parametros parametros) {
        this.chat = chat;
        this.limitador = limitador;
        this.captcha = captcha;
        this.rechazos = rechazos;
        this.huellas = huellas;
        this.bloqueados = bloqueados;
        this.parametros = parametros;
    }

    /** Si el chat está disponible en la tienda actual. */
    public boolean disponible() {
        ChatAtencion c = chat.getIfAvailable();
        return c != null && c.disponible();
    }

    public ChatAtencion.Inicio iniciar(Inicio s, String clave, String ip) {
        ChatAtencion c = requerido();
        String telefono = s == null ? null : telefono(s.telefono());
        try {
            limitador.chat(ContextoEmpresa.requerida(), ip);
        } catch (ErrorNegocio e) {
            rechazos.registrar("LIMITE_IP_CHAT", telefono);
            throw e;
        }
        if (s == null) throw ErrorNegocio.validacion("texto", "Escriba su mensaje");
        if (s.sitioWeb() != null && !s.sitioWeb().isBlank()) {
            rechazos.registrar("CAMPO_TRAMPA", telefono);
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", "La solicitud no es válida");
        }
        if (clave == null || clave.isBlank() || clave.length() > 100) {
            throw ErrorNegocio.validacion("Idempotency-Key",
                    "La cabecera Idempotency-Key es obligatoria (hasta 100 caracteres)");
        }
        if (telefono != null && bloqueados.existsById(telefono)) {
            rechazos.registrar("TELEFONO_BLOQUEADO", telefono);
            throw ErrorNegocio.accesoDenegado("TELEFONO_BLOQUEADO", "Este teléfono no puede usar el chat de la tienda");
        }
        switch (captcha.verificar(s.captcha(), ip)) {
            case VALIDO -> { }
            case INVALIDO -> {
                rechazos.registrar("CAPTCHA_INVALIDO", telefono);
                throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "CAPTCHA_INVALIDO",
                        "La verificación de seguridad no es válida; vuelve a intentarlo");
            }
            case NO_DISPONIBLE -> throw ErrorNegocio.noDisponible("CAPTCHA_NO_DISPONIBLE",
                    "No se pudo verificar la seguridad; intenta en unos minutos");
            case NO_CONFIGURADO -> {
                if (parametros.booleano(PedidosPublicosServicio.CAPTCHA_OBLIGATORIO, null, true)) {
                    throw ErrorNegocio.noDisponible("CAPTCHA_NO_CONFIGURADO",
                            "La plataforma no tiene configurada la verificación de seguridad");
                }
            }
        }
        return c.iniciar(s.nombre(), telefono, s.texto(), clave.trim(), huellas.ip(ip));
    }

    public ChatAtencion.MensajeChat enviar(String token, Envio s, String ip) {
        ChatAtencion c = requerido();
        UUID conversacion = c.conversacion(token);
        limitador.mensajeChat(ip, conversacion);
        return c.enviar(token, s == null ? null : s.texto());
    }

    public ChatAtencion.Mensajes mensajes(String token, long despuesDe, String ip) {
        ChatAtencion c = requerido();
        limitador.consulta(ip);
        return c.mensajes(token, despuesDe);
    }

    private ChatAtencion requerido() {
        ChatAtencion c = chat.getIfAvailable();
        if (c == null || !c.disponible()) {
            throw new ErrorNegocio(HttpStatus.NOT_FOUND, "CHAT_NO_DISPONIBLE", "El chat no está disponible en esta tienda");
        }
        return c;
    }

    /** Teléfono opcional en el formato de la tienda: +51 y 9 dígitos que empiezan con 9; 400 si no. */
    private static String telefono(String t) {
        if (t == null || t.isBlank()) return null;
        String digitos = t.replaceAll("[\\s()-]", "");
        if (digitos.matches("9\\d{8}")) digitos = "+51" + digitos;
        if (digitos.matches("51\\d{9}")) digitos = "+" + digitos;
        if (!ConfiguracionServicio.WHATSAPP.matcher(digitos).matches()) {
            throw ErrorNegocio.validacion("telefono", "El teléfono es +51 seguido de 9 dígitos que empieza con 9");
        }
        return digitos;
    }
}
