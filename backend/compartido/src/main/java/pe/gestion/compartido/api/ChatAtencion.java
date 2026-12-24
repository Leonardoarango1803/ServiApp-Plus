package pe.gestion.compartido.api;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Chat web de la tienda pública, en la empresa actual. Lo implementa la mesa de ayuda; la tienda web lo expone con su
 * captcha y sus límites. Sin la mesa de ayuda no hay implementación y el chat no está disponible.
 */
public interface ChatAtencion {

    /** Mensaje visible para el visitante: nunca notas internas ni el nombre de quien atendió. */
    record MensajeChat(long secuencia, String autor, String texto, OffsetDateTime enviadoEn) {}

    /** Conversación iniciada: el token en claro solo viaja en esta respuesta. */
    record Inicio(UUID conversacionId, String token, String saludo, List<MensajeChat> mensajes) {}

    /** Mensajes posteriores a la secuencia pedida y la última secuencia, para la consulta siguiente. */
    record Mensajes(List<MensajeChat> mensajes, long ultimaSecuencia) {}

    /** Si el chat está habilitado y el módulo activo. */
    boolean disponible();

    /** Saludo configurado, o nulo. */
    String saludo();

    /**
     * Inicia una conversación del canal CHAT_WEB. Con la misma clave de idempotencia devuelve la misma conversación
     * con un token nuevo. {@code telefono} es opcional (E.164) e {@code ipHash} es la huella de la IP.
     */
    Inicio iniciar(String nombre, String telefono, String texto, String idempotencia, String ipHash);

    /** Mensaje del visitante; 404 si el token no es válido o venció. */
    MensajeChat enviar(String token, String texto);

    /** Mensajes del visitante y de la tienda después de la secuencia; 404 si el token no es válido o venció. */
    Mensajes mensajes(String token, long despuesDe);

    /** Id de la conversación del token, para limitar por conversación; 404 si no es válido o venció. */
    UUID conversacion(String token);
}
