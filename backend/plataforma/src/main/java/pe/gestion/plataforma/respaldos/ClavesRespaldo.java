package pe.gestion.plataforma.respaldos;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import javax.crypto.SecretKey;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.respaldo.CifradoFlujo;
import pe.gestion.compartido.seguridad.CifradorAesGcm;

/**
 * Claves de cifrado de los respaldos: la actual ({@code RESPALDOS_CLAVE_CIFRADO}) cifra los nuevos; las anteriores
 * ({@code RESPALDOS_CLAVES_ANTERIORES}) solo leen respaldos viejos. Sin clave actual no se respalda.
 */
@Component
public class ClavesRespaldo {

    private static final Logger log = LoggerFactory.getLogger(ClavesRespaldo.class);

    private final Optional<SecretKey> actual;
    private final Map<String, SecretKey> todas = new HashMap<>();

    ClavesRespaldo(@Value("${app.respaldos.clave-cifrado:}") String actual,
                   @Value("${app.respaldos.claves-anteriores:}") String anteriores) {
        this.actual = CifradorAesGcm.clave(actual);
        this.actual.ifPresent(c -> todas.put(CifradoFlujo.idDe(c), c));
        if (anteriores != null) {
            for (String a : anteriores.split(",")) {
                CifradorAesGcm.clave(a).ifPresent(c -> todas.put(CifradoFlujo.idDe(c), c));
            }
        }
        if (this.actual.isEmpty()) {
            log.warn("Sin RESPALDOS_CLAVE_CIFRADO válida (32 bytes en base64): los respaldos están desactivados");
        }
    }

    public boolean configurada() {
        return actual.isPresent();
    }

    public Optional<SecretKey> actual() {
        return actual;
    }

    public Optional<SecretKey> porId(String id) {
        return Optional.ofNullable(todas.get(id));
    }
}
