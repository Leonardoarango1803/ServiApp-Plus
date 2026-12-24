package pe.gestion.compartido.numeros;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.util.RawValue;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio maximo-numeros-en-solicitudes (issue #3): todo decimal recibido tiene un valor absoluto menor que
 * 10 000 000 000, y un número que igual no cabe en su columna responde 400 en vez de 409.
 */
class MaximoValorTest extends PruebaIntegracion {

    private static final String OTRO = UUID.randomUUID().toString();

    private EmpresaPrueba e;

    @BeforeEach
    void empresa() {
        e = nuevaEmpresa();
    }

    private void rechazado(String caso, String campo, Respuesta r) {
        assertThat(r.estado()).as(caso + " " + r.cuerpo()).isEqualTo(400);
        assertThat(r.codigo()).as(caso).isEqualTo("VALIDACION");
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).as(caso).isEqualTo(campo);
        assertThat(r.cuerpo().path("errores").get(0).path("mensaje").asText()).as(caso)
                .isEqualTo(NumeroFueraDeLimite.MENSAJE);
    }

    private JsonNode exigir(Respuesta r, int estado) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(estado);
        return r.cuerpo();
    }

    private String almacen() {
        return get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
    }

    @Test
    void precioEnormeDentroDelLimiteDeDigitos() {
        Respuesta r = post_("/api/v1/ventas", e.token(), Map.of(
                "lineas", List.of(Map.of("productoId", OTRO, "cantidad", 1, "precioUnitario", new RawValue("1E+20"))),
                "pagos", List.of(Map.of("medioPago", "EFECTIVO", "monto", 10))));
        rechazado("venta", "lineas[0].precioUnitario", r);
        assertThat(filas(baseDe(e.id()), "SELECT id FROM venta")).as("no registra la venta").isEmpty();
    }

    @Test
    void montoEnElBordeSeAdmite() {
        Respuesta r = post_("/api/v1/gastos-fijos", e.token(), Map.of("categoria", "LUZ",
                "monto", new BigDecimal("9999999999.99")));
        // El tope común lo deja pasar: lo que responda el servicio no es un rechazo del monto por el límite.
        JsonNode errores = r.cuerpo().path("errores");
        boolean porElTope = r.estado() == 400 && errores.size() > 0
                && NumeroFueraDeLimite.MENSAJE.equals(errores.get(0).path("mensaje").asText());
        assertThat(porElTope).as(r.cuerpo().toString()).isFalse();
    }

    @Test
    void cantidadNegativaEnorme() {
        Respuesta r = post_("/api/v1/inventario/ajustes", e.token(), Map.of("almacenId", almacen(), "motivo", "CONTEO",
                "conteos", List.of(Map.of("productoId", OTRO, "cantidadContada", new RawValue("-1E+12")))));
        rechazado("ajuste", "conteos[0].cantidadContada", r);
    }

    @Test
    void parametroDecimal() {
        rechazado("parametro", "valor", put_("/api/v1/parametros/TOLERANCIA_CAJA", e.token(),
                Map.of("valor", "1E+15")));
        assertThat(get_("/api/v1/parametros/TOLERANCIA_CAJA", e.token()).texto("valor")).isEqualTo("0.00");
    }

    @Test
    void totalQueNoCabeEnSuColumna() {
        String proveedor = exigir(post_("/api/v1/proveedores", e.token(), Map.of("nombre", "Textiles Rosita")), 201)
                .path("id").asText();
        Respuesta r = post_("/api/v1/compras", e.token(), Map.of("proveedorId", proveedor,
                "lineas", List.of(Map.of("descripcion", "Tela", "cantidad", new BigDecimal("9000000000"),
                        "costoUnitario", new BigDecimal("9000000000")))));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(400);
        assertThat(r.codigo()).isEqualTo("VALIDACION");
        assertThat(r.cuerpo().has("errores")).isFalse();
        assertThat(filas(baseDe(e.id()), "SELECT id FROM compra")).as("no registra la compra").isEmpty();
    }
}
