package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.inventario.InventarioApi;

/** Cambio precios-y-promociones, tareas 1.1 y 1.3: módulo, permisos y último costo de compra. */
class PreciosModuloTest extends PruebaPrecios {

    @Autowired
    InventarioApi inventario;

    @Test
    void empresaNuevaTieneElModuloYSusPermisos() {
        assertThat(modulos()).anyMatch(m -> m.path("codigo").asText().equals("PRECIOS")
                && m.path("accesible").asBoolean());
        JsonNode admin = elementos(exigir(get_("/api/v1/roles", e.token()), 200)).stream()
                .filter(r -> r.path("nombre").asText().equals("Administrador")).findFirst().orElseThrow();
        assertThat(elementos(admin.path("permisos"))).extracting(JsonNode::asText)
                .contains("PRECIOS:VER", "PRECIOS:CAMBIAR", "PRECIOS:PROMOCIONES");
    }

    @Test
    void ultimoCostoDeCompraEsElDelUltimoIngresoConCosto() {
        String martillo = producto("MART-01", 18, 25, null, 10);
        ingreso(martillo, "COMPRA", 5, 20);
        ingreso(martillo, "COMPRA", 5, 22);
        ingreso(martillo, "DEVOLUCION_CLIENTE", 1, 99);
        String sinIngresos = producto("CLAVO", 1, 2, null, null);

        Map<UUID, BigDecimal> costos = ContextoEmpresa.ejecutarComo(e.id(), () -> inventario.ultimosCostos(
                List.of(UUID.fromString(martillo), UUID.fromString(sinIngresos))));

        assertThat(costos.get(UUID.fromString(martillo))).isEqualByComparingTo("22");
        assertThat(costos).doesNotContainKey(UUID.fromString(sinIngresos));
    }
}
