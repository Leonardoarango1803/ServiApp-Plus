package pe.gestion.facturacion.servicio;

import java.util.LinkedHashMap;
import java.util.Map;

import javax.crypto.SecretKey;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.CifradorAesGcm;

/**
 * Cifra las credenciales de la cuenta del proveedor de facturación con AES-256-GCM y la clave
 * {@code FACTURACION_CLAVE_CIFRADO} (32 bytes en base64). Sin la clave la facturación responde 503
 * {@code FACTURACION_NO_CONFIGURADA}. También enmascara las credenciales en vistas, registros y errores.
 */
@Component
public class CredencialesFacturacion {

    private static final Logger LOG = LoggerFactory.getLogger(CredencialesFacturacion.class);
    private static final TypeReference<LinkedHashMap<String, String>> MAPA = new TypeReference<>() {};
    private static final String PUNTOS = "••••";

    private final SecretKey clave;
    private final ObjectMapper mapper;

    CredencialesFacturacion(@Value("${app.facturacion.clave-cifrado:}") String base64, ObjectMapper mapper) {
        this.mapper = mapper;
        this.clave = CifradorAesGcm.clave(base64).orElse(null);
        if (clave == null) {
            LOG.warn("Facturación electrónica deshabilitada: falta FACTURACION_CLAVE_CIFRADO válida (32 bytes en base64)");
        }
    }

    /** Si hay una clave de cifrado válida. */
    public boolean configurado() {
        return clave != null;
    }

    /** Lanza 503 {@code FACTURACION_NO_CONFIGURADA} si falta la clave. */
    public void exigir() {
        if (clave == null) {
            throw ErrorNegocio.noDisponible("FACTURACION_NO_CONFIGURADA",
                    "La facturación electrónica no está habilitada en este servidor: falta la clave de cifrado");
        }
    }

    public String cifrar(Map<String, String> valores) {
        exigir();
        try {
            return CifradorAesGcm.cifrar(clave, mapper.writeValueAsBytes(valores));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("No se pudieron cifrar las credenciales");
        }
    }

    public Map<String, String> descifrar(String texto) {
        exigir();
        if (texto == null) {
            throw ErrorNegocio.regla("CUENTA_SIN_CREDENCIALES", "La cuenta de facturación no tiene credenciales");
        }
        try {
            return mapper.readValue(CifradorAesGcm.descifrar(clave, texto), MAPA);
        } catch (Exception e) {
            // Sin detalles: el mensaje de la excepción no debe llevar datos de las credenciales.
            throw ErrorNegocio.regla("CREDENCIALES_ILEGIBLES",
                    "No se pudieron leer las credenciales de la cuenta de facturación: vuelva a conectarla");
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
        return r.length() <= 500 ? r : r.substring(0, 500);
    }
}
