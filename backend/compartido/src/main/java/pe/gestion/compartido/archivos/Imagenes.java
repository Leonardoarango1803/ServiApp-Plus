package pe.gestion.compartido.archivos;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Valida imágenes JPEG, PNG y WebP por su contenido, no por el nombre ni la extensión. Las dimensiones se leen del
 * encabezado: con ImageIO para JPEG y PNG, y con un lector propio de los encabezados VP8, VP8L y VP8X para WebP.
 */
public final class Imagenes {

    private Imagenes() {}

    public static final String JPEG = "image/jpeg";
    public static final String PNG = "image/png";
    public static final String WEBP = "image/webp";

    /** Imagen válida: tipo detectado, extensión, dimensiones, tamaño y huella SHA-256. */
    public record Imagen(String tipo, String extension, int ancho, int alto, int tamano, String sha256,
                         byte[] contenido) {}

    /**
     * Devuelve la imagen o lanza 400 en {@code campo} si no es JPEG, PNG o WebP, pesa más de {@code maxBytes} o
     * algún lado está fuera de {@code minLado}..{@code maxLado} píxeles.
     */
    public static Imagen validar(byte[] bytes, long maxBytes, int minLado, int maxLado, String campo) {
        if (bytes == null || bytes.length == 0) {
            throw ErrorNegocio.validacion(campo, "El archivo está vacío");
        }
        if (bytes.length > maxBytes) {
            throw ErrorNegocio.validacion(campo, "El archivo supera " + (maxBytes / (1024 * 1024)) + " MB");
        }
        String tipo = tipo(bytes);
        if (tipo == null) {
            throw ErrorNegocio.validacion(campo, "El archivo no es una imagen JPEG, PNG o WebP");
        }
        int[] dim = WEBP.equals(tipo) ? dimensionesWebp(bytes) : dimensionesImageIo(bytes);
        if (dim == null) {
            throw ErrorNegocio.validacion(campo, "No se pudo leer la imagen");
        }
        if (dim[0] < minLado || dim[1] < minLado || dim[0] > maxLado || dim[1] > maxLado) {
            throw ErrorNegocio.validacion(campo, "Cada lado de la imagen debe medir de " + minLado + " a " + maxLado
                    + " píxeles");
        }
        String extension = switch (tipo) {
            case JPEG -> "jpg";
            case PNG -> "png";
            default -> "webp";
        };
        return new Imagen(tipo, extension, dim[0], dim[1], bytes.length, sha256(bytes), bytes);
    }

    /** Tipo según los primeros bytes, o nulo si no es una imagen aceptada. */
    static String tipo(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return JPEG;
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return PNG;
        if (b.length >= 30 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return WEBP;
        return null;
    }

    private static int[] dimensionesImageIo(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(in);
            if (!lectores.hasNext()) return null;
            ImageReader lector = lectores.next();
            try {
                lector.setInput(in, true, true);
                return new int[] {lector.getWidth(0), lector.getHeight(0)};
            } finally {
                lector.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static int u8(byte[] b, int i) {
        return b[i] & 0xFF;
    }

    static int[] dimensionesWebp(byte[] b) {
        String chunk = new String(b, 12, 4, java.nio.charset.StandardCharsets.US_ASCII);
        switch (chunk) {
            case "VP8 " -> {
                if (u8(b, 23) != 0x9D || u8(b, 24) != 0x01 || u8(b, 25) != 0x2A) return null;
                int ancho = (u8(b, 26) | u8(b, 27) << 8) & 0x3FFF;
                int alto = (u8(b, 28) | u8(b, 29) << 8) & 0x3FFF;
                return new int[] {ancho, alto};
            }
            case "VP8L" -> {
                if (u8(b, 20) != 0x2F) return null;
                int bits = u8(b, 21) | u8(b, 22) << 8 | u8(b, 23) << 16 | u8(b, 24) << 24;
                return new int[] {(bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1};
            }
            case "VP8X" -> {
                int ancho = (u8(b, 24) | u8(b, 25) << 8 | u8(b, 26) << 16) + 1;
                int alto = (u8(b, 27) | u8(b, 28) << 8 | u8(b, 29) << 16) + 1;
                return new int[] {ancho, alto};
            }
            default -> {
                return null;
            }
        }
    }

    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
