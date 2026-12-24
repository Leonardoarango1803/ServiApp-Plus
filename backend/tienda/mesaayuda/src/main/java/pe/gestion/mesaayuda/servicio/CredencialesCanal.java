package pe.gestion.mesaayuda.servicio;

import java.nio.charset.StandardCharsets;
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
 * Cifra las credenciales de los canales con AES-256-GCM y la clave {@code MESA_AYUDA_CLAVE_CIFRADO} (32 bytes en
 * base64). Sin la clave no se pueden conectar canales: 503 {@code MESA_AYUDA_NO_CONFIGURADA}. También enmascara las
 * credenciales en vistas, registros y errores.
 */
@Component
public class CredencialesCanal {

    private static final Logger LOG = LoggerFactory.getLogger(CredencialesCanal.class);
    private static final TypeReference<LinkedHashMap<String, String>> MAPA = new TypeReference<>() {};
    private static final String PUNTOS = "••••";

    private final SecretKey clave;
    private final ObjectMapper mapper;

    CredencialesCanal(@Value("${app.mesa-ayuda.clave-cifrado:}") String base64, ObjectMapper mapper) {
        this.mapper = mapper;
        this.clave = CifradorAesGcm.clave(base64).orElse(null);
        if (clave == null) {
            LOG.warn("Canales de la mesa de ayuda deshabilitados: falta MESA_AYUDA_CLAVE_CIFRADO válida (32 bytes en base64)");
        }
    }

    public boolean configurado() {
        return clave != null;
    }

    public void exigir() {
        if (clave == null) {
            throw ErrorNegocio.noDisponible("MESA_AYUDA_NO_CONFIGURADA",
                    "Los canales de atención no están habilitados en este servidor: falta la clave de cifrado");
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
            throw ErrorNegocio.regla("CANAL_SIN_CREDENCIALES", "El canal no tiene credenciales");
        }
        try {
            return mapper.readValue(CifradorAesGcm.descifrar(clave, texto), MAPA);
        } catch (Exception e) {
            throw ErrorNegocio.regla("CREDENCIALES_ILEGIBLES",
                    "No se pudieron leer las credenciales del canal: vuelva a ingresarlas");
        }
    }

    public String cifrarTexto(String valor) {
        exigir();
        return CifradorAesGcm.cifrar(clave, valor.getBytes(StandardCharsets.UTF_8));
    }

    public String descifrarTexto(String texto) {
        exigir();
        try {
            return new String(CifradorAesGcm.descifrar(clave, texto), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw ErrorNegocio.regla("CREDENCIALES_ILEGIBLES", "No se pudo leer el token de verificación del canal");
        }
    }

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
