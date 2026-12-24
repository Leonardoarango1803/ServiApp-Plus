package pe.gestion.tiendaweb.proteccion;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Huellas con la sal {@code TIENDA_WEB_SAL}: la de la IP (HMAC-SHA256, la IP en claro nunca se guarda), el código de
 * seguimiento de cada pedido y su hash. El código se deriva del pedido con la sal, así repetir el registro con la
 * misma clave de idempotencia devuelve el mismo código sin guardarlo en claro.
 */
@Component
public class Huellas {

    /** Sin letras ni dígitos que se confundan (0/O, 1/I/L). */
    private static final String ALFABETO = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";

    private final byte[] sal;

    Huellas(@Value("${app.tienda-web.sal:}") String sal) {
        // Sin sal configurada se usa una aleatoria por proceso: lo seguro por defecto, aunque los códigos de una
        // repetición después de reiniciar ya no coinciden.
        this.sal = (sal == null || sal.isBlank() ? UUID.randomUUID().toString() : sal).getBytes(StandardCharsets.UTF_8);
    }

    private byte[] hmac(String texto) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(sal, "HmacSHA256"));
            return mac.doFinal(texto.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public String ip(String ip) {
        return ip == null ? null : HexFormat.of().formatHex(hmac("ip:" + ip));
    }

    /** Código de seguimiento de 8 caracteres del pedido. */
    public String codigo(UUID pedidoId) {
        byte[] h = hmac("codigo:" + pedidoId);
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) sb.append(ALFABETO.charAt((h[i] & 0xFF) % ALFABETO.length()));
        return sb.toString();
    }

    public static String hash(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Compara el código con el hash guardado en tiempo constante; el código se normaliza a mayúsculas. */
    public static boolean coincide(String codigo, String hashGuardado) {
        String h = hash(codigo == null ? "" : codigo.trim().toUpperCase());
        return MessageDigest.isEqual(h.getBytes(StandardCharsets.US_ASCII),
                (hashGuardado == null ? "" : hashGuardado).getBytes(StandardCharsets.US_ASCII));
    }
}
