package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tarea 5.1: escenarios del spec plataforma/implementacion-empresas. */
class ImplementacionTest extends PruebaBackoffice {

    private String ruta(EmpresaPrueba e) {
        return "/api/v1/plataforma/empresas/" + e.id() + "/implementacion";
    }

    private JsonNode checklist(EmpresaPrueba e) {
        return get_(ruta(e), tokenOperador()).cuerpo();
    }

    private JsonNode paso(JsonNode checklist, String paso) {
        for (JsonNode p : checklist.path("pasos")) {
            if (p.path("paso").asText().equals(paso)) return p;
        }
        throw new AssertionError("Sin paso " + paso);
    }

    private Respuesta marcar(EmpresaPrueba e, String paso, String estado, String nota) {
        Map<String, Object> cuerpo = nota == null ? Map.of("estado", estado) : Map.of("estado", estado, "nota", nota);
        return post_(ruta(e) + "/" + paso, tokenOperador(), cuerpo);
    }

    @Test
    void empresaRecienActivadaYPasosAutomaticos() {
        EmpresaPrueba e = nuevaEmpresa();
        JsonNode c = checklist(e);
        assertThat(c.path("estado").asText()).isEqualTo("EN_CURSO");
        assertThat(paso(c, "SEDE").path("estado").asText()).isEqualTo("COMPLETO");
        assertThat(paso(c, "ALMACEN").path("estado").asText()).isEqualTo("COMPLETO");
        for (String p : new String[] {"PRODUCTOS", "USUARIOS", "CAJA", "PRIMERA_VENTA", "CAPACITACION"}) {
            assertThat(paso(c, p).path("estado").asText()).as(p).isEqualTo("PENDIENTE");
        }
        assertThat(c.path("resueltos").asInt()).isEqualTo(2);
        assertThat(c.path("aplicables").asInt()).isEqualTo(7);

        for (int i = 0; i < 10; i++) crearProducto(e.token(), "I-" + i);
        JsonNode despues = checklist(e);
        assertThat(paso(despues, "PRODUCTOS").path("estado").asText()).isEqualTo("COMPLETO");
        assertThat(paso(despues, "PRODUCTOS").path("valor").asLong()).isEqualTo(10);
        // El listado conoce el avance guardado
        JsonNode lista = get_("/api/v1/plataforma/empresas?implementacion=EN_CURSO&tamano=100", tokenOperador()).cuerpo();
        JsonNode fila = lista.path("contenido").findParents("id").stream()
                .filter(f -> f.path("id").asText().equals(e.id().toString())).findFirst().orElseThrow();
        assertThat(fila.path("avance").asInt()).isEqualTo(3 * 100 / 7);
    }

    @Test
    void moduloNoContratadoNoAplica() {
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(delete_("/api/v1/plataforma/empresas/" + e.id() + "/modulos/CAJA", tokenOperador()).estado())
                .isEqualTo(204);
        JsonNode c = checklist(e);
        assertThat(paso(c, "CAJA").path("estado").asText()).isEqualTo("NO_APLICA");
        assertThat(c.path("aplicables").asInt()).isEqualTo(6);
    }

    @Test
    void pasosManualesOmitidosYCompletarLaImplementacion() {
        OperadorPrueba ventas = operador("VENTAS");
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta cap = marcar(e, "CAPACITACION", "COMPLETO", "Capacitación remota de 1 hora con la dueña");
        assertThat(cap.estado()).as(cap.cuerpo().toString()).isEqualTo(200);
        JsonNode p = paso(cap.cuerpo(), "CAPACITACION");
        assertThat(p.path("estado").asText()).isEqualTo("COMPLETO");
        assertThat(p.path("nota").asText()).isEqualTo("Capacitación remota de 1 hora con la dueña");
        assertThat(p.path("operadorId").isNull()).isFalse();
        assertThat(p.path("fecha").isNull()).isFalse();
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/historial?tipo=IMPLEMENTACION", tokenOperador())
                .cuerpo().path("contenido")).isNotEmpty();

        // Un paso automático no se completa a mano y omitir exige motivo
        assertThat(marcar(e, "PRODUCTOS", "COMPLETO", null).estado()).isEqualTo(400);
        assertThat(marcar(e, "PRIMERA_VENTA", "OMITIDO", null).estado()).isEqualTo(400);
        Respuesta omitido = marcar(e, "PRIMERA_VENTA", "OMITIDO", "Solo usará inventario por ahora");
        assertThat(paso(omitido.cuerpo(), "PRIMERA_VENTA").path("estado").asText()).isEqualTo("OMITIDO");
        assertThat(omitido.cuerpo().path("resueltos").asInt()).isEqualTo(4);
        // Vuelve a pendiente
        assertThat(marcar(e, "PRIMERA_VENTA", "PENDIENTE", null).cuerpo().path("resueltos").asInt()).isEqualTo(3);

        // Responsable asignado por ventas
        Respuesta resp = put_(ruta(e) + "/responsable", ventas.token(), Map.of("operadorId", ventas.id()));
        assertThat(resp.estado()).isEqualTo(200);
        assertThat(resp.texto("responsableId")).isEqualTo(ventas.id().toString());

        // Se resuelven los demás y queda COMPLETA, sin volver atrás
        for (String s : new String[] {"PRODUCTOS", "USUARIOS", "CAJA", "PRIMERA_VENTA"}) {
            marcar(e, s, "OMITIDO", "No aplica por ahora");
        }
        JsonNode completa = checklist(e);
        assertThat(completa.path("estado").asText()).isEqualTo("COMPLETA");
        assertThat(completa.path("completadaEn").isNull()).isFalse();
        JsonNode lista = get_("/api/v1/plataforma/empresas?implementacion=COMPLETA&tamano=100", tokenOperador()).cuerpo();
        JsonNode fila = lista.path("contenido").findParents("id").stream()
                .filter(f -> f.path("id").asText().equals(e.id().toString())).findFirst().orElseThrow();
        assertThat(fila.path("avance").asInt()).isEqualTo(100);
        assertThat(fila.path("responsableId").asText()).isEqualTo(ventas.id().toString());

        marcar(e, "PRODUCTOS", "PENDIENTE", null);
        assertThat(checklist(e).path("estado").asText()).isEqualTo("COMPLETA");
    }
}
