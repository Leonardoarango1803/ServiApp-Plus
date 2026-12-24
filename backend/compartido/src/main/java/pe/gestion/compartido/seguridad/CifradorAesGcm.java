package pe.gestion.compartido.seguridad;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cifrado AES-256-GCM sin estado: IV aleatorio de 12 bytes por valor, delante del texto cifrado, todo en base64. La
 * clave son 32 bytes en base64 que cada módulo toma de su propia variable de entorno.
 */
public final class CifradorAesGcm {

    private static final int IV = 12;
    private static final SecureRandom AZAR = new SecureRandom();

    private CifradorAesGcm() {}

    /** La clave AES, o vacío si el texto no es base64 válido de 32 bytes. */
    public static Optional<SecretKey> clave(String base64) {
        if (base64 == null || base64.isBlank()) {
            return Optional.empty();
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(base64.trim());
            return bytes.length == 32 ? Optional.of(new SecretKeySpec(bytes, "AES")) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static String cifrar(SecretKey clave, byte[] claro) {
        try {
            byte[] iv = new byte[IV];
            AZAR.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, clave, new GCMParameterSpec(128, iv));
            byte[] cifrado = c.doFinal(claro);
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(IV + cifrado.length).put(iv).put(cifrado)
                    .array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el valor");
        }
    }

    /** Descifra; lanza {@link IllegalArgumentException} sin detalles si la clave no corresponde o el texto se alteró. */
    public static byte[] descifrar(SecretKey clave, String texto) {
        try {
            byte[] todo = Base64.getDecoder().decode(texto);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, clave, new GCMParameterSpec(128, todo, 0, IV));
            return c.doFinal(todo, IV, todo.length - IV);
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new IllegalArgumentException("No se pudo descifrar el valor");
        }
    }
}
