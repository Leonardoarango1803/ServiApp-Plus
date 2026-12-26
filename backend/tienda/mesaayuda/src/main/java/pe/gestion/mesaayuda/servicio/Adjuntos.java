package pe.gestion.mesaayuda.servicio;

import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Component;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.archivos.Imagenes;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.mesaayuda.datos.MesaAyuda;

/**
 * Archivos de la mesa de ayuda en {@code ARCHIVOS_DIR}, por empresa, en la carpeta {@code mesa-ayuda}. El tipo se
 * detecta por el contenido, nunca por el nombre ni por lo que declara quien lo envía:
 * <ul>
 *   <li>entrantes: imagen, audio o documento de hasta 16 MB;</li>
 *   <li>salientes: imágenes JPEG o PNG de hasta 5 MB y documentos PDF de hasta 10 MB.</li>
 * </ul>
 */
@Component
public class Adjuntos {

    static final long MAX_ENTRANTE = pe.gestion.mesaayuda.canales.ClienteMeta.MAX_DESCARGA;
    static final long MAX_IMAGEN = 5L * 1024 * 1024;
    static final long MAX_PDF = 10L * 1024 * 1024;
    static final String PDF = "application/pdf";
    static final String CARPETA = "atencion";

    public record Archivo(String ruta, String tipo, long tamano, String sha256, String tipoMensaje) {}

    private final AlmacenArchivos almacen;

    Adjuntos(AlmacenArchivos almacen) {
        this.almacen = almacen;
    }

    /** Guarda un adjunto entrante; lanza 422 ADJUNTO_MUY_GRANDE si pasa de 16 MB. */
    public Archivo entrante(byte[] contenido, String declarado) {
        if (contenido == null || contenido.length == 0) {
            throw ErrorNegocio.regla("ADJUNTO_VACIO", "El adjunto está vacío");
        }
        if (contenido.length > MAX_ENTRANTE) {
            throw ErrorNegocio.regla("ADJUNTO_MUY_GRANDE", "El adjunto pasa de 16 MB");
        }
        String tipo = detectar(contenido);
        if (tipo == null) {
            tipo = declarado != null && declarado.matches("[a-z]+/[a-zA-Z0-9.+-]+") ? declarado
                    : "application/octet-stream";
        }
        return guardar(contenido, tipo);
    }

    /** Valida y guarda un adjunto saliente: JPEG o PNG hasta 5 MB, PDF hasta 10 MB; si no, 400. */
    public Archivo saliente(byte[] contenido) {
        if (contenido == null || contenido.length == 0) {
            throw ErrorNegocio.validacion("archivo", "Adjunte un archivo");
        }
        String tipo = detectar(contenido);
        if (Imagenes.JPEG.equals(tipo) || Imagenes.PNG.equals(tipo)) {
            if (contenido.length > MAX_IMAGEN) {
                throw ErrorNegocio.validacion("archivo", "Las imágenes se envían hasta 5 MB");
            }
        } else if (PDF.equals(tipo)) {
            if (contenido.length > MAX_PDF) {
                throw ErrorNegocio.validacion("archivo", "Los PDF se envían hasta 10 MB");
            }
        } else {
            throw ErrorNegocio.validacion("archivo", "Solo se envían imágenes JPEG o PNG y documentos PDF");
        }
        return guardar(contenido, tipo);
    }

    public byte[] abrir(String ruta) {
        return ruta == null ? null : almacen.abrir(ruta).orElse(null);
    }

    public void eliminar(String ruta) {
        if (ruta != null) almacen.eliminar(ruta);
    }

    private Archivo guardar(byte[] contenido, String tipo) {
        String ruta = almacen.guardar(ContextoEmpresa.requerida(), CARPETA, extension(tipo), contenido);
        return new Archivo(ruta, tipo, contenido.length, Imagenes.sha256(contenido), tipoMensaje(tipo));
    }

    /** IMAGEN, AUDIO o DOCUMENTO según el tipo del archivo. */
    static String tipoMensaje(String tipo) {
        if (tipo == null) return MesaAyuda.DOCUMENTO;
        if (tipo.startsWith("image/")) return MesaAyuda.IMAGEN;
        if (tipo.startsWith("audio/")) return MesaAyuda.AUDIO;
        return MesaAyuda.DOCUMENTO;
    }

    /** Tipo por las firmas de los formatos usuales de WhatsApp; nulo si no se reconoce. */
    static String detectar(byte[] b) {
        if (empieza(b, 0, 0xFF, 0xD8, 0xFF)) return Imagenes.JPEG;
        if (empieza(b, 0, 0x89, 0x50, 0x4E, 0x47)) return Imagenes.PNG;
        if (texto(b, 0, "RIFF") && texto(b, 8, "WEBP")) return Imagenes.WEBP;
        if (texto(b, 0, "GIF8")) return "image/gif";
        if (texto(b, 0, "%PDF")) return PDF;
        if (texto(b, 0, "OggS")) return "audio/ogg";
        if (texto(b, 0, "#!AMR")) return "audio/amr";
        if (texto(b, 0, "ID3") || empieza(b, 0, 0xFF, 0xFB)) return "audio/mpeg";
        if (texto(b, 4, "ftyp")) {
            String marca = b.length >= 12 ? new String(b, 8, 4, StandardCharsets.US_ASCII) : "";
            return marca.startsWith("M4A") ? "audio/mp4" : "video/mp4";
        }
        if (empieza(b, 0, 0x50, 0x4B, 0x03, 0x04)) return "application/zip";
        return null;
    }

    private static String extension(String tipo) {
        return switch (tipo) {
            case Imagenes.JPEG -> "jpg";
            case Imagenes.PNG -> "png";
            case Imagenes.WEBP -> "webp";
            case "image/gif" -> "gif";
            case PDF -> "pdf";
            case "audio/ogg" -> "ogg";
            case "audio/amr" -> "amr";
            case "audio/mpeg" -> "mp3";
            case "audio/mp4" -> "m4a";
            case "video/mp4" -> "mp4";
            default -> "bin";
        };
    }

    private static boolean empieza(byte[] b, int desde, int... firma) {
        if (b.length < desde + firma.length) return false;
        for (int i = 0; i < firma.length; i++) {
            if ((b[desde + i] & 0xFF) != firma[i]) return false;
        }
        return true;
    }

    private static boolean texto(byte[] b, int desde, String firma) {
        byte[] f = firma.getBytes(StandardCharsets.US_ASCII);
        if (b.length < desde + f.length) return false;
        for (int i = 0; i < f.length; i++) {
            if (b[desde + i] != f[i]) return false;
        }
        return true;
    }
}
