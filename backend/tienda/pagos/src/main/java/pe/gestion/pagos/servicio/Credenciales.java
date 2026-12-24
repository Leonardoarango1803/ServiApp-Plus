package pe.gestion.pagos.servicio;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Cifra las credenciales de las cuentas de pasarela con AES-256-GCM (IV aleatorio de 12 bytes por valor) usando la
 * clave {@code PAGOS_CLAVE_CIFRADO}: 32 bytes en base64. Sin la clave, o con una clave inválida, los pagos en línea
 * quedan deshabilitados y se informa al arrancar. También enmascara las credenciales en vistas, registros y errores.
 */
@Component
public class Credenciales {

    private static final Logger LOG = LoggerFactory.getLogger(Credenciales.class);
    private static final TypeReference<LinkedHashMap<String, String>> MAPA = new TypeReference<>() {};
    private static final String PUNTOS = "••••";
    private static final int IV = 12;

    private final SecretKey clave;
    private final ObjectMapper mapper;
    private final SecureRandom azar = new SecureRandom();

    Credenciales(@Value("${app.pagos.clave-cifrado:}") String base64, ObjectMapper mapper) {
        this.mapper = mapper;
        SecretKey k = null;
        if (base64 == null || base64.isBlank()) {
            LOG.warn("Pagos en línea deshabilitados: falta configurar PAGOS_CLAVE_CIFRADO");
        } else {
            try {
                byte[] bytes = Base64.getDecoder().decode(base64.trim());
                if (bytes.length == 32) {
                    k = new SecretKeySpec(bytes, "AES");
                } else {
                    LOG.warn("Pagos en línea deshabilitados: PAGOS_CLAVE_CIFRADO debe tener 32 bytes en base64");
                }
            } catch (IllegalArgumentException e) {
                LOG.warn("Pagos en línea deshabilitados: PAGOS_CLAVE_CIFRADO no es base64 válido");
            }
        }
        this.clave = k;
    }

    /** Si hay una clave de cifrado válida. */
    public boolean configurado() {
        return clave != null;
    }

    /** Lanza 503 {@code PAGOS_NO_CONFIGURADOS} si falta la clave. */
    public void exigir() {
        if (clave == null) {
            throw ErrorNegocio.noDisponible("PAGOS_NO_CONFIGURADOS",
                    "Los pagos en línea no están habilitados en este servidor: falta la clave de cifrado");
        }
    }

    public String cifrar(Map<String, String> valores) {
        exigir();
        try {
            byte[] iv = new byte[IV];
            azar.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, clave, new GCMParameterSpec(128, iv));
            byte[] cifrado = c.doFinal(mapper.writeValueAsBytes(valores));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(IV + cifrado.length).put(iv).put(cifrado)
                    .array());
        } catch (Exception e) {
            throw new IllegalStateException("No se pudieron cifrar las credenciales");
        }
    }

    public Map<String, String> descifrar(String texto) {
        exigir();
        if (texto == null) {
            throw ErrorNegocio.regla("CUENTA_SIN_CREDENCIALES", "La cuenta no tiene credenciales");
        }
        try {
            byte[] todo = Base64.getDecoder().decode(texto);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, clave, new GCMParameterSpec(128, todo, 0, IV));
            byte[] claro = c.doFinal(todo, IV, todo.length - IV);
            return mapper.readValue(new String(claro, StandardCharsets.UTF_8), MAPA);
        } catch (Exception e) {
            // Sin detalles: el mensaje de la excepción no debe llevar datos de las credenciales.
            throw ErrorNegocio.regla("CREDENCIALES_ILEGIBLES",
                    "No se pudieron leer las credenciales de la cuenta: vuelva a conectarla");
        }
    }

    /** Cada credencial como "••••" y sus últimos 4 caracteres. */
    public static Map<String, String> mascara(Map<String, String> valores) {
        Map<String, String> m = new LinkedHashMap<>();
        valores.forEach((k, v) -> m.put(k, enmascarar(v)));
        return m;
    }

    public static String enmascarar(String valor) {
        if (valor == null || valor.length() <= 4) {
            return PUNTOS;
        }
        return PUNTOS + valor.substring(valor.length() - 4);
    }

    /** Reemplaza en el texto cualquier credencial completa por su máscara (registros y mensajes de error). */
    public static String limpiar(String texto, Map<String, String> valores) {
        if (texto == null || valores == null) {
            return texto;
        }
        String r = texto;
        for (String v : valores.values()) {
            if (v != null && v.length() >= 4) {
                r = r.replace(v, enmascarar(v));
            }
        }
        return r.length() <= 300 ? r : r.substring(0, 300);
    }
}
