package pe.gestion.facturacion.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.compartido.error.ErrorNegocio;

/** Cambio facturacion-electronica-sunat, tarea 1.4: credenciales del proveedor cifradas con su propia clave. */
class CredencialesFacturacionTest {

    private static String claveAleatoria() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    @Test
    void cifraDescifraYEnmascara() {
        CredencialesFacturacion c = new CredencialesFacturacion(claveAleatoria(), new ObjectMapper());
        Map<String, String> valores = Map.of("usuario", "empresa-demo", "clave", "pse_test_9f8e7d61");
        String cifrado = c.cifrar(valores);
        assertThat(cifrado).doesNotContain("pse_test_9f8e7d61").doesNotContain("empresa-demo");
        assertThat(c.descifrar(cifrado)).isEqualTo(valores);
        assertThat(CredencialesFacturacion.mascara(valores)).containsEntry("clave", "••••7d61");
        assertThat(CredencialesFacturacion.limpiar("fallo con pse_test_9f8e7d61", valores))
                .isEqualTo("fallo con ••••7d61");
    }

    @Test
    void otraClaveNoLeeLasCredenciales() {
        String cifrado = new CredencialesFacturacion(claveAleatoria(), new ObjectMapper()).cifrar(Map.of("clave", "x1"));
        CredencialesFacturacion otra = new CredencialesFacturacion(claveAleatoria(), new ObjectMapper());
        assertThatThrownBy(() -> otra.descifrar(cifrado)).isInstanceOf(ErrorNegocio.class)
                .hasMessageNotContaining("x1");
    }

    @Test
    void sinClaveRespondeNoConfigurada() {
        CredencialesFacturacion c = new CredencialesFacturacion("", new ObjectMapper());
        assertThat(c.configurado()).isFalse();
        assertThatThrownBy(() -> c.cifrar(Map.of("clave", "x")))
                .isInstanceOfSatisfying(ErrorNegocio.class, e -> {
                    assertThat(e.codigo()).isEqualTo("FACTURACION_NO_CONFIGURADA");
                    assertThat(e.estado().value()).isEqualTo(503);
                });
    }
}
