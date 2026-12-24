package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.seguridad.CifradorAesGcm;

/** Tarea 1.4: el cifrado AES-GCM compartido descifra lo que cifra y rechaza una clave errónea. */
class CifradorAesGcmTest {

    private static String claveAleatoria() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    @Test
    void cifraYDescifraConLaMismaClave() {
        SecretKey k = CifradorAesGcm.clave(claveAleatoria()).orElseThrow();
        String a = CifradorAesGcm.cifrar(k, "token-secreto".getBytes(StandardCharsets.UTF_8));
        String b = CifradorAesGcm.cifrar(k, "token-secreto".getBytes(StandardCharsets.UTF_8));
        assertThat(a).isNotEqualTo(b).doesNotContain("token-secreto");
        assertThat(new String(CifradorAesGcm.descifrar(k, a), StandardCharsets.UTF_8)).isEqualTo("token-secreto");
    }

    @Test
    void rechazaUnaClaveErroneaOInvalida() {
        SecretKey k = CifradorAesGcm.clave(claveAleatoria()).orElseThrow();
        SecretKey otra = CifradorAesGcm.clave(claveAleatoria()).orElseThrow();
        String c = CifradorAesGcm.cifrar(k, "x".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> CifradorAesGcm.descifrar(otra, c)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("x");
        assertThat(CifradorAesGcm.clave("corta")).isEmpty();
        assertThat(CifradorAesGcm.clave(Base64.getEncoder().encodeToString(new byte[16]))).isEmpty();
        assertThat(CifradorAesGcm.clave(null)).isEmpty();
    }
}
