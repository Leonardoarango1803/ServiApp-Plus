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
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(tipo))
                .cacheControl(cache)
                .eTag("\"" + sha256 + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(contenido);
    }
}
