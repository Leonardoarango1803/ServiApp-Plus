package pe.gestion.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Cambio separar-bien-el-csv-de-ingreso: separador, decimales y columnas del archivo de ingreso. */
class IngresoCsvTest extends PruebaIntegracion {

    EmpresaPrueba e;
    String tienda;
    String ace;

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
        tienda = get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
        ace = post_("/api/v1/productos", e.token(), Map.of("codigo", "ACE-01", "nombre", "Aceite", "unidad", "UND",
                "costo", 1, "precio", 9, "stockMinimo", 0)).texto("id");
    }

    private Respuesta cargar(String texto) {
        MockMultipartFile archivo = new MockMultipartFile("archivo", "compra.csv", "text/csv",
                texto.getBytes(StandardCharsets.UTF_8));
        return ejecutar(multipart("/api/v1/inventario/ingresos/csv").file(archivo).param("almacenId", tienda),
                e.token(), null);
    }

    /** Carga el archivo y comprueba lo que quedó guardado en el kárdex. */
    private void entra(String texto, String cantidad, String costo) {
        String antes = total();
        Respuesta r = cargar(texto);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(new java.math.BigDecimal(total()).subtract(new java.math.BigDecimal(antes)))
                .isEqualByComparingTo(cantidad);
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM kardex WHERE movimiento_id = '" + r.texto("id")
                + "' AND cantidad = " + cantidad + " AND costo_unitario = " + costo)).hasSize(1);
    }

    private JsonNode falla(String texto, int linea, String campo) {
        String antes = total();
        Respuesta r = cargar(texto);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        JsonNode errores = r.cuerpo().path("errores");
        assertThat(errores).hasSize(1);
        assertThat(errores.get(0).path("linea").asInt()).isEqualTo(linea);
        assertThat(errores.get(0).path("campo").asText(null)).isEqualTo(campo);
        assertThat(total()).as("no se carga nada").isEqualTo(antes);
        return errores.get(0);
    }

    private String total() {
        return get_("/api/v1/inventario/productos/" + ace + "/stock", e.token()).cuerpo().path("total").asText();
    }

    @Test
    void decimalesConComaYConPunto() {
        // Sin costo indicado, el ingreso usa el del producto.
        entra("ACE-01;7,5", "7.5", "1");
        entra("codigo;cantidad;costo\nACE-01;3;2,50", "3", "2.50");
        entra("\n\ncodigo;cantidad;costo\r\nACE-01;3.5;2.25\r\n", "3.5", "2.25");
        entra("ACE-01;0,250;2", "0.25", "2");
        entra("codigo,cantidad,costo\nACE-01,7.5,2.50", "7.5", "2.50");
    }

    @Test
    void unNumeroDudosoDaError() {
        JsonNode error = falla("ACE-01;1;2\nACE-01;1,234;2", 2, "cantidad");
        assertThat(error.path("mensaje").asText()).contains("1234").contains("1,2340");
        entra("ACE-01;1,2340;2", "1.234", "2");
        falla("ACE-01;1;1,234", 1, "costo");
        falla("ACE-01;-1,234", 1, "cantidad");
        falla("ACE-01;1.234,50", 1, "cantidad");
        falla("ACE-01;1,234.50", 1, "cantidad");
        falla("ACE-01;1,234,567", 1, "cantidad");
        falla("ACE-01;1,", 1, "cantidad");
        // Lo que Excel guarda entre comillas en un archivo con coma.
        falla("codigo,cantidad\nACE-01,\"7,5\"", 2, null);
    }

    @Test
    void elPuntoEsDudosoSiElArchivoUsaComaDecimal() {
        entra("ACE-01;1.250;2.50", "1.25", "2.50");
        entra("ACE-01;0.250;2,50", "0.25", "2.50");
        entra("ACE-01;1,2500;2,50", "1.25", "2.50");
        JsonNode error = falla("ACE-01;1.234;2,50", 1, "cantidad");
        assertThat(error.path("mensaje").asText()).contains("1234").contains("1,2340");
        // La coma decimal puede venir en una línea posterior.
        falla("ACE-01;1;1.234\nACE-01;7,5;2", 1, "costo");
    }

    @Test
    void laCabeceraVaEnSuOrden() {
        assertThat(falla("codigo;costo;cantidad\nACE-01;2,50;3", 1, null).path("mensaje").asText())
                .contains("codigo;cantidad;costo");
        falla("codigo,cantidad,precio\nACE-01,3,9", 1, null);
        falla("codigo\nACE-01", 1, null);
        falla("codigo;cantidad;costo;nota\nACE-01;3;2", 1, null);
        entra("Codigo; Cantidad ;COSTO\nACE-01;3;2", "3", "2");
    }

    @Test
    void loQueSeGuardariaRedondeadoDaError() {
        falla("ACE-01;1,2345", 1, "cantidad");
        falla("ACE-01;0.0004", 1, "cantidad");
        falla("ACE-01;1;0,00001", 1, "costo");
        entra("ACE-01;1.2340;0,12340", "1.234", "0.1234");
    }

    @Test
    void topes() {
        for (String linea : new String[] {"a\n", "a;1;2;3\n"}) {
            Respuesta r = cargar(linea.repeat(10_001));
            assertThat(r.estado()).isEqualTo(400);
            assertThat(r.cuerpo().toString()).contains("10000").hasSizeLessThan(2000);
        }
        JsonNode error = falla("X".repeat(5000) + ";1", 1, "codigo");
        assertThat(error.path("mensaje").asText()).hasSizeLessThan(100);
    }

    @Test
    void unArchivoUsaUnSoloSeparador() {
        falla("ACE-01;3;2.50\nACE-01,4,2.50", 2, null);
        falla("ACE-01,3,2.50\nACE-01;4;2.50", 2, null);
    }

    @Test
    void columnas() {
        falla("codigo,cantidad\nACE-01,7,5", 2, null);
        falla("ACE-01;3;2;nota", 1, null);
        // Solo la primera línea puede ser la cabecera.
        falla("codigo;cantidad;costo\ncodigo;1;2", 2, "codigo");
        entra("ACE-01;3;;", "3", "1");
        entra("codigo;cantidad;;\nACE-01;3;;", "3", "1");
    }
}
