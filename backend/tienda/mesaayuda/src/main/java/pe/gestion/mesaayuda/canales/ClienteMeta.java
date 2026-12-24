package pe.gestion.mesaayuda.canales;

/**
 * Llamadas HTTP a la Graph API de Meta. En las pruebas lo reemplaza un doble que guarda lo enviado. Nunca lanza por un
 * estado HTTP de error: lo devuelve; lanza {@link CanalMensajeria.EnvioRechazado} solo si no hubo respuesta.
 */
public interface ClienteMeta {

    record Respuesta(int estado, String cuerpo) {
        public boolean ok() {
            return estado >= 200 && estado < 300;
        }
    }

    Respuesta get(String ruta, String token);

    Respuesta postJson(String ruta, String token, String json);

    Respuesta subir(String ruta, String token, String mime, String nombre, byte[] contenido);

    /** Contenido de una URL absoluta de descarga de Meta, con el token. */
    byte[] descargar(String url, String token);
}
