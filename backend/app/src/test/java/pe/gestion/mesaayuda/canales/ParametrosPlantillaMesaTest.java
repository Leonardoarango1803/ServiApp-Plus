package pe.gestion.mesaayuda.canales;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Cambio proteger-reversion-chat-y-avisos (issue #19), tarea 1.2: las plantillas que envía la mesa de ayuda limpian
 * saltos de línea, tabulaciones y espacios seguidos de cada parámetro.
 */
class ParametrosPlantillaMesaTest {

    @Test
    void cadaParametroQuedaEnUnaLinea() {
        assertThat(WhatsAppCloud.limpiar("Pedido\t123")).isEqualTo("Pedido 123");
        assertThat(WhatsAppCloud.limpiar("Línea 1\r\nLínea 2")).isEqualTo("Línea 1 Línea 2");
        assertThat(WhatsAppCloud.limpiar("a     b")).isEqualTo("a b");
        assertThat(WhatsAppCloud.limpiar(null)).isEmpty();
        // Separadores Unicode y controles de dirección (revisión de seguridad del cambio).
        assertThat(WhatsAppCloud.limpiar("Rosa\u2028Pedido pagado")).isEqualTo("Rosa Pedido pagado");
        assertThat(WhatsAppCloud.limpiar("Rosa\u2029\u0085Luz\u00A0\u3000Ana\u202Eolleh")).isEqualTo("Rosa Luz Ana olleh");
        // Un emoji compuesto con U+200D se conserva.
        assertThat(WhatsAppCloud.limpiar("Hola \uD83D\uDC69\u200D\uD83D\uDCBB")).isEqualTo("Hola \uD83D\uDC69\u200D\uD83D\uDCBB");
    }
}
