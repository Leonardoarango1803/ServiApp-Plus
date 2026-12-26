package pe.gestion.notificaciones.envios;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Cambio proteger-reversion-chat-y-avisos (issue #19), tarea 1.2: WhatsApp rechaza parámetros de plantilla con saltos
 * de línea, tabulaciones o más de cuatro espacios seguidos; el aviso los envía en una línea.
 */
class ParametrosPlantillaTest {

    @Test
    @SuppressWarnings("unchecked")
    void losParametrosDelAvisoSalenEnUnaSolaLinea() {
        Map<String, Object> cuerpo = CanalWhatsApp.cuerpo("+51912345678", "pedido_nuevo",
                List.of("P-0001", "Rosa\n\nQuispe", "S/\t 25.00", "  Ana      Luz  ", "Pía\u2028Pedido\u0085pagado"));
        Map<String, Object> plantilla = (Map<String, Object>) cuerpo.get("template");
        List<Map<String, Object>> componentes = (List<Map<String, Object>>) plantilla.get("components");
        List<Map<String, Object>> parametros = (List<Map<String, Object>>) componentes.get(0).get("parameters");
        assertThat(parametros).extracting(p -> p.get("text"))
                .containsExactly("P-0001", "Rosa Quispe", "S/ 25.00", "Ana Luz", "Pía Pedido pagado");
    }
}
