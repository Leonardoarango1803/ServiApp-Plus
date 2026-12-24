package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.precios.PruebaPrecios;

/** Cambio reportes-personalizados, tarea 1.1: el módulo y sus permisos en una empresa nueva. */
class ReportesModuloTest extends PruebaPrecios {

    @Test
    void empresaNuevaTieneElModuloYSusPermisos() {
        assertThat(modulos()).anyMatch(m -> m.path("codigo").asText().equals("REPORTES")
                && m.path("accesible").asBoolean());
        JsonNode admin = elementos(exigir(get_("/api/v1/roles", e.token()), 200)).stream()
                .filter(r -> r.path("nombre").asText().equals("Administrador")).findFirst().orElseThrow();
        assertThat(elementos(admin.path("permisos"))).extracting(JsonNode::asText)
                .contains("REPORTES:VER", "REPORTES:DISENAR");
    }
}
