package pe.gestion.plataforma.respaldos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Optional;
import java.util.Random;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.respaldo.CifradoFlujo;

/** Cifrado por segmentos de los respaldos: ida y vuelta, clave equivocada, alteración, truncado y rotación. */
class CifradoFlujoTest {

    private static SecretKey clave() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return new SecretKeySpec(b, "AES");
    }

    private static byte[] cifrar(byte[] claro, SecretKey k) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (OutputStream c = CifradoFlujo.cifrar(out, k)) {
            c.write(claro);
        }
        return out.toByteArray();
    }

    private static byte[] descifrar(byte[] cifrado, SecretKey... claves) throws IOException {
        try (InputStream in = CifradoFlujo.descifrar(new ByteArrayInputStream(cifrado), id ->
                Arrays.stream(claves).filter(k -> CifradoFlujo.idDe(k).equals(id)).findFirst())) {
            return in.readAllBytes();
        }
    }

    @Test
    void idaYVueltaDe50MbPorFlujo() throws Exception {
        SecretKey k = clave();
        Random azar = new Random(7);
        byte[] bloque = new byte[1024 * 1024];
        MessageDigest original = MessageDigest.getInstance("SHA-256");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (OutputStream c = CifradoFlujo.cifrar(out, k)) {
            for (int i = 0; i < 50; i++) {
                azar.nextBytes(bloque);
                original.update(bloque);
                c.write(bloque, 0, 1000);           // escrituras de tamaños irregulares
                c.write(bloque, 1000, bloque.length - 1000);
            }
        }
        byte[] cifrado = out.toByteArray();
        assertThat(cifrado.length).isGreaterThan(50 * 1024 * 1024);
        assertThat(CifradoFlujo.idClave(new ByteArrayInputStream(cifrado))).isEqualTo(CifradoFlujo.idDe(k));

        MessageDigest leido = MessageDigest.getInstance("SHA-256");
        long total = 0;
        try (InputStream in = CifradoFlujo.descifrar(new ByteArrayInputStream(cifrado), id -> Optional.of(k))) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                leido.update(buf, 0, n);
                total += n;
            }
        }
        assertThat(total).isEqualTo(50L * 1024 * 1024);
        assertThat(leido.digest()).isEqualTo(original.digest());
    }

    @Test
    void contenidoVacioYPequeno() throws Exception {
        SecretKey k = clave();
        assertThat(descifrar(cifrar(new byte[0], k), k)).isEmpty();
        assertThat(descifrar(cifrar("ñandú, \"comillas\"\n".getBytes(), k), k)).isEqualTo("ñandú, \"comillas\"\n".getBytes());
    }

    @Test
    void claveEquivocadaNoDescifra() throws Exception {
        byte[] cifrado = cifrar(new byte[100_000], clave());
        // Una clave que no se tiene no dice que el archivo esté dañado: puede agregarse y volver a intentarse.
        assertThatThrownBy(() -> descifrar(cifrado, clave())).isInstanceOf(IOException.class)
                .isNotInstanceOf(CifradoFlujo.Danado.class);
    }

    @Test
    void unByteAlteradoSeDetecta() throws Exception {
        SecretKey k = clave();
        byte[] cifrado = cifrar(new byte[200_000], k);
        // En la cabecera, el id de la clave cambia: se lee como una clave que no se tiene.
        byte[] cabecera = cifrado.clone();
        cabecera[5] ^= 1;
        assertThatThrownBy(() -> descifrar(cabecera, k)).isInstanceOf(IOException.class);
        for (int posicion : new int[] {0, cifrado.length / 2, cifrado.length - 3}) {
            byte[] alterado = cifrado.clone();
            alterado[posicion] ^= 1;
            assertThatThrownBy(() -> descifrar(alterado, k)).isInstanceOf(CifradoFlujo.Danado.class);
        }
    }

    @Test
    void truncadoOConBytesDeMasSeDetecta() throws Exception {
        SecretKey k = clave();
        byte[] cifrado = cifrar(new byte[200_000], k);
        assertThatThrownBy(() -> descifrar(Arrays.copyOf(cifrado, cifrado.length - 20), k))
                .isInstanceOf(CifradoFlujo.Danado.class);
        // Sin el último segmento (corte justo en un límite de segmento).
        assertThatThrownBy(() -> descifrar(Arrays.copyOf(cifrado, 70_000), k)).isInstanceOf(CifradoFlujo.Danado.class);
        assertThatThrownBy(() -> descifrar(Arrays.copyOf(cifrado, cifrado.length + 4), k))
                .isInstanceOf(CifradoFlujo.Danado.class);
        assertThatThrownBy(() -> descifrar(Arrays.copyOf(cifrado, 3), k)).isInstanceOf(CifradoFlujo.Danado.class);
    }

    @Test
    void respaldoConClaveAnteriorSeDescifraTrasRotar() throws Exception {
        SecretKey anterior = clave();
        SecretKey nueva = clave();
        byte[] cifrado = cifrar("respaldo viejo".getBytes(), anterior);
        assertThat(descifrar(cifrado, nueva, anterior)).isEqualTo("respaldo viejo".getBytes());
        assertThatThrownBy(() -> descifrar(cifrado, nueva)).isInstanceOf(IOException.class);
    }
}
