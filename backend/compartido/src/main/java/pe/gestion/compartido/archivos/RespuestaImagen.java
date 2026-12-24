package pe.gestion.compartido.archivos;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Respuesta de una imagen guardada: su tipo detectado, caché por huella y {@code nosniff}. */
public final class RespuestaImagen {

    private RespuestaImagen() {}

    public static ResponseEntity<byte[]> de(String tipo, String sha256, byte[] contenido, boolean publica) {
        CacheControl cache = publica ? CacheControl.maxAge(Duration.ofDays(1)).cachePublic()
                : CacheControl.maxAge(Duration.ofHours(1)).cachePrivate();
        return con(cache, tipo, sha256, contenido);
    }

    /**
     * Imagen privada que el navegador guarda pero confirma por su huella en cada uso: para rutas cuyo contenido depende
     * de la empresa de la sesión y que no la llevan en la dirección.
     */
    public static ResponseEntity<byte[]> revalidada(String tipo, String sha256, byte[] contenido) {
        return con(CacheControl.noCache().cachePrivate(), tipo, sha256, contenido);
    }

    private static ResponseEntity<byte[]> con(CacheControl cache, String tipo, String sha256, byte[] contenido) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(tipo))
                .cacheControl(cache)
                .eTag("\"" + sha256 + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(contenido);
    }
}
