package pe.gestion.almacenes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 9.1 y 9.2: escenarios del spec tienda/almacenes-ubicaciones. */
class AlmacenesTest extends PruebaIntegracion {

    EmpresaPrueba empresa;

    @BeforeEach
    void preparar() {
        empresa = nuevaEmpresa();
    }

    @Test
    void laEmpresaNuevaTieneSuAlmacenTiendaYPuedeCrearSecundarios() {
        assertThat(get_("/api/v1/almacenes", empresa.token()).cuerpo().findValuesAsText("tipo")).containsExactly("TIENDA");

        Respuesta r = post_("/api/v1/almacenes", empresa.token(),
                Map.of("codigo", "ALM-02", "nombre", "Almacén 2", "tipo", "SECUNDARIO"));
        assertThat(r.estado()).isEqualTo(201);
        assertThat(get_("/api/v1/almacenes", empresa.token()).cuerpo().findValuesAsText("codigo")).contains("ALM-02");
    }

    @Test
    void segundaTiendaEnLaMismaSedeSeRechaza() {
        Respuesta r = post_("/api/v1/almacenes", empresa.token(),
                Map.of("codigo", "TIENDA-2", "nombre", "Otra tienda", "tipo", "TIENDA"));
        assertThat(r.estado()).isEqualTo(409);
    }

    @Test
    void jerarquiaPersonalizadaDeNiveles() {
        put_("/api/v1/almacenes/niveles", empresa.token(), Map.of("niveles", List.of("Pasillo", "Góndola", "Repisa")));
        String almacen = post_("/api/v1/almacenes", empresa.token(),
                Map.of("codigo", "ALM-01", "nombre", "Principal", "tipo", "PRINCIPAL")).texto("id");
        String base = "/api/v1/almacenes/" + almacen + "/ubicaciones";

        Respuesta pasillo = post_(base, empresa.token(), Map.of("codigo", "P1", "nombre", "Pasillo 1"));
        assertThat(pasillo.estado()).isEqualTo(201);
        assertThat(pasillo.texto("nivelNombre")).isEqualTo("Pasillo");

        // Una repisa no puede colgar directamente de un pasillo.
        Respuesta repisaMal = post_(base, empresa.token(),
                Map.of("codigo", "R1", "nombre", "Repisa 1", "nivel", 3, "padreId", pasillo.id()));
        assertThat(repisaMal.estado()).isEqualTo(422);
        assertThat(repisaMal.codigo()).isEqualTo("NIVEL_UBICACION_INVALIDO");

        Respuesta gondola = post_(base, empresa.token(),
                Map.of("codigo", "G1", "nombre", "Góndola 1", "nivel", 2, "padreId", pasillo.id()));
        assertThat(gondola.estado()).isEqualTo(201);
        Respuesta repisa = post_(base, empresa.token(),
                Map.of("codigo", "R1", "nombre", "Repisa 1", "nivel", 3, "padreId", gondola.id()));
        assertThat(repisa.estado()).isEqualTo(201);
        assertThat(repisa.texto("codigoCompleto")).isEqualTo("P1-G1-R1");
        assertThat(repisa.texto("ruta")).isEqualTo("Pasillo 1, Góndola 1, Repisa 1");

        // No existe un cuarto nivel.
        assertThat(post_(base, empresa.token(), Map.of("codigo", "X", "nombre", "X", "padreId", repisa.id())).estado())
                .isEqualTo(422);
        // Código completo único dentro del almacén.
        assertThat(post_(base, empresa.token(), Map.of("codigo", "P1", "nombre", "Duplicado")).estado()).isEqualTo(409);
    }

    @Test
    void ubicacionConYSinCoordenadas() {
        String almacen = post_("/api/v1/almacenes", empresa.token(),
                Map.of("codigo", "ALM-03", "nombre", "Depósito", "tipo", "SECUNDARIO")).texto("id");
        String base = "/api/v1/almacenes/" + almacen + "/ubicaciones";
        Respuesta zona = post_(base, empresa.token(), Map.of("codigo", "Z", "nombre", "Zona A"));
        Respuesta g3 = post_(base, empresa.token(), Map.of("codigo", "G3", "nombre", "Góndola 3", "padreId", zona.id(),
                "espacio", Map.of("x", 4, "y", 0, "z", 2, "ancho", 1.2, "alto", 1.8, "profundidad", 0.5)));
        assertThat(g3.estado()).isEqualTo(201);

        JsonNode espacio = get_(base + "/" + g3.id(), empresa.token()).cuerpo().path("espacio");
        assertThat(espacio.path("x").decimalValue()).isEqualByComparingTo("4");
        assertThat(espacio.path("z").decimalValue()).isEqualByComparingTo("2");
        assertThat(espacio.path("ancho").decimalValue()).isEqualByComparingTo("1.2");
        assertThat(espacio.path("alto").decimalValue()).isEqualByComparingTo("1.8");
        assertThat(espacio.path("profundidad").decimalValue()).isEqualByComparingTo("0.5");

        Respuesta sinEspacio = get_(base + "/" + zona.id(), empresa.token());
        assertThat(sinEspacio.estado()).isEqualTo(200);
        assertThat(sinEspacio.cuerpo().has("espacio")).isFalse();
    }
}
