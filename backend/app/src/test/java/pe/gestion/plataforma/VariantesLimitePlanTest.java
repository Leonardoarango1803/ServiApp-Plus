package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio variantes-de-producto: la generación respeta el límite PRODUCTOS del plan. */
class VariantesLimitePlanTest extends PruebaBackoffice {

    @Test
    void generaLoQueCabeEInformaElResto() {
        String plan = planPropio(new BigDecimal("10.00"), null, Map.of("PRODUCTOS", 5));
        EmpresaPrueba e = nuevaEmpresa();
        pagar(e.id(), plan, 10.00);
        crearProducto(e.token(), "SUELTO-1");

        Respuesta m = post_("/api/v1/modelos-producto", e.token(), Map.of("codigo", "POLO", "nombre", "Polo", "unidad", "UND",
                "precio", 40, "costo", 22, "atributos", List.of("TALLA", "COLOR")));
        assertThat(m.estado()).as(m.cuerpo().toString()).isEqualTo(201);
        Respuesta g = post_("/api/v1/modelos-producto/" + m.texto("id") + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", List.of("S", "M", "L"), "COLOR", List.of("NEG", "BLA"))));
        assertThat(g.estado()).as(g.cuerpo().toString()).isEqualTo(200);
        JsonNode r = g.cuerpo();
        assertThat(r.path("creadas")).hasSize(4);
        assertThat(r.path("omitidas")).hasSize(2);
        assertThat(r.path("omitidas").findValuesAsText("motivo")).containsOnly("LIMITE_PLAN");
    }
}
