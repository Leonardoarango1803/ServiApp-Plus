package pe.gestion.auth.seguridad;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Par de claves RSA para firmar (RS256) y validar los tokens de acceso. */
public record ClavesJwt(RSAPublicKey publica, RSAPrivateKey privada) {

    private static final Logger log = LoggerFactory.getLogger(ClavesJwt.class);

    public static ClavesJwt desde(PropiedadesSeguridad.Jwt p) {
        try {
            if (p.clavePrivada().isBlank() || p.clavePublica().isBlank()) {
                log.warn("Claves JWT no configuradas: se genera un par temporal (solo para desarrollo)");
                KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
                gen.initialize(2048);
                KeyPair par = gen.generateKeyPair();
                return new ClavesJwt((RSAPublicKey) par.getPublic(), (RSAPrivateKey) par.getPrivate());
            }
            KeyFactory kf = KeyFactory.getInstance("RSA");
            RSAPrivateKey privada = (RSAPrivateKey) kf.generatePrivate(new PKCS8EncodedKeySpec(pem(p.clavePrivada())));
            RSAPublicKey publica = (RSAPublicKey) kf.generatePublic(new X509EncodedKeySpec(pem(p.clavePublica())));
            return new ClavesJwt(publica, privada);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudieron cargar las claves JWT", e);
        }
    }

    private static byte[] pem(String texto) {
        String limpio = texto.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(limpio);
    }
}
