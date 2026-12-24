package pe.gestion.mesaayuda.canales;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Un canal de mensajería externo (hoy WhatsApp Cloud). Agregar correo, Messenger o Instagram es implementar esta
 * interfaz: la bandeja y los tickets no cambian. Las credenciales llegan descifradas y nunca deben quedar en un error.
 */
public interface CanalMensajeria {

    /** Mensaje entrante interpretado; {@code momento} es la hora que informa el canal. */
    record Entrante(String idExterno, String telefono, String nombre, String tipo, String texto, String mediaId,
                    String mime, String nombreArchivo, OffsetDateTime momento) {}

    /** Estado de entrega de un mensaje saliente: ENVIADO, ENTREGADO, LEIDO o FALLIDO. */
    record EstadoEntrega(String idExterno, String estado, String error, OffsetDateTime momento) {}

    record Notificacion(List<Entrante> mensajes, List<EstadoEntrega> estados) {}

    record Descarga(byte[] contenido, String mime) {}

    /** El canal rechazó el envío o no respondió; el mensaje no lleva credenciales. */
    class EnvioRechazado extends RuntimeException {
        public EnvioRechazado(String mensaje) {
            super(mensaje);
        }
    }

    String tipo();

    /** Nombres de las credenciales que pide el canal. */
    List<String> credenciales();

    /** Verifica las credenciales con el proveedor; vacío si son válidas, o el mensaje del proveedor. */
    Optional<String> verificar(Map<String, String> cred);

    /** Envía un texto y devuelve el id externo del mensaje. */
    String enviarTexto(Map<String, String> cred, String telefono, String texto);

    /** Sube y envía un adjunto (IMAGEN o DOCUMENTO) y devuelve el id externo del mensaje. */
    String enviarAdjunto(Map<String, String> cred, String telefono, String tipo, String mime, String nombre,
                         byte[] contenido, String leyenda);

    /** Envía una plantilla aprobada con sus parámetros y devuelve el id externo del mensaje. */
    String enviarPlantilla(Map<String, String> cred, String telefono, String plantilla, String idioma,
                           List<String> parametros);

    Descarga descargarAdjunto(Map<String, String> cred, String mediaId);

    /** Si la firma de la notificación corresponde al secreto del canal. */
    boolean verificarFirma(Map<String, String> cred, Map<String, String> cabeceras, String cuerpo);

    Notificacion interpretar(String cuerpo);
}
