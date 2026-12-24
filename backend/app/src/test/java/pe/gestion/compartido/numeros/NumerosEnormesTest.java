package pe.gestion.compartido.numeros;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.convert.ConversionFailedException;
import org.springframework.core.convert.ConversionService;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.util.RawValue;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio acotar-numeros-en-solicitudes, tareas 3.1 a 3.3: un número con un exponente enorme se rechaza rápido, con 400
 * {@code VALIDACION} en su campo, en una ruta de cada módulo que recibe montos, en los textos que el sistema convierte
 * en número y en los parámetros de la URL. Facturación tiene su caso en {@code EmisionManualTest.validaciones}.
 */
@Timeout(120)
class NumerosEnormesTest extends PruebaIntegracion {

    private static final RawValue ENORME = new RawValue("1E+999999999");
    private static final RawValue DIMINUTO = new RawValue("1E-999999999");
    private static final String OTRO = UUID.randomUUID().toString();

    @Autowired
    @Qualifier("mvcConversionService")
    private ConversionService conversion;

    private EmpresaPrueba e;

    @BeforeEach
    void empresa() {
        e = nuevaEmpresa();
    }

    /** Ejecuta la solicitud y comprueba que responde en menos de un segundo 400 VALIDACION en el campo esperado. */
    private JsonNode rechazado(String caso, String campo, Supplier<Respuesta> solicitud) {
        long inicio = System.nanoTime();
        Respuesta r = solicitud.get();
        long ms = (System.nanoTime() - inicio) / 1_000_000;
        assertThat(r.estado()).as(caso + " " + r.cuerpo()).isEqualTo(400);
        assertThat(r.codigo()).as(caso).isEqualTo("VALIDACION");
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).as(caso).isEqualTo(campo);
        assertThat(r.cuerpo().toString()).as(caso).doesNotContain("999999999", "com.fasterxml", "java.");
        assertThat(ms).as(caso + " tardó " + ms + " ms").isLessThan(1000);
        return r.cuerpo();
    }

    private static Map<String, Object> venta(Object precio) {
        return Map.of("lineas", List.of(Map.of("productoId", OTRO, "cantidad", 1, "precioUnitario", precio)),
                "pagos", List.of(Map.of("medio", "EFECTIVO", "monto", 10)));
    }

    @Test
    void unaRutaPorModulo() {
        String t = e.token();
        // Calienta la ruta para que el tiempo medido sea el de la validación y no el del primer arranque de MockMvc.
        post_("/api/v1/ventas", t, venta(ENORME));

        // ventas (VentasController): por número, por exponente negativo y como texto.
        JsonNode cuerpo = rechazado("ventas", "lineas[0].precioUnitario",
                () -> post_("/api/v1/ventas", t, venta(ENORME)));
        assertThat(cuerpo.path("errores").get(0).path("mensaje").asText()).isEqualTo(NumeroFueraDeLimite.MENSAJE);
        rechazado("ventas, exponente negativo", "lineas[0].precioUnitario",
                () -> post_("/api/v1/ventas", t, venta(DIMINUTO)));
        rechazado("ventas, como texto", "lineas[0].precioUnitario",
                () -> post_("/api/v1/ventas", t, venta("1E+999999999")));
        assertThat(filas(baseDe(e.id()), "SELECT id FROM venta")).as("no registra la venta").isEmpty();

        // plataforma (PlataformaController): crear un plan.
        String operador = tokenOperador();
        rechazado("plataforma", "precio", () -> post_("/api/v1/plataforma/planes", operador,
                Map.of("codigo", "ENORME", "nombre", "Enorme", "precio", ENORME, "modulos", List.of())));
        // caja (CajaController): un movimiento de caja.
        rechazado("caja", "monto", () -> post_("/api/v1/cajas/sesiones/" + OTRO + "/movimientos", t,
                Map.of("tipo", "INGRESO", "monto", ENORME)));
        // catálogo (ModelosController): el precio propio de una variante.
        rechazado("catalogo", "precio", () -> put_("/api/v1/modelos-producto/" + OTRO + "/variantes/" + OTRO
                + "/precio-propio", t, Map.of("precio", ENORME)));
        // compras (ComprasController): una línea de compra.
        rechazado("compras", "lineas[0].cantidad", () -> post_("/api/v1/compras", t,
                Map.of("lineas", List.of(Map.of("descripcion", "Tela", "cantidad", ENORME, "costoUnitario", 1)))));
        // finanzas (GastosFijosController): un gasto, con exponente negativo.
        rechazado("finanzas", "monto", () -> post_("/api/v1/gastos-fijos", t,
                Map.of("categoria", "LUZ", "monto", DIMINUTO)));
        // inventario (InventarioController): una línea de ingreso.
        rechazado("inventario", "lineas[0].cantidad", () -> post_("/api/v1/inventario/ingresos", t,
                Map.of("almacenId", OTRO, "motivo", "COMPRA",
                        "lineas", List.of(Map.of("productoId", OTRO, "cantidad", ENORME)))));
        // pagos (CobrosEnLineaController): un reembolso.
        rechazado("pagos", "monto", () -> post_("/api/v1/cobros-en-linea/" + OTRO + "/reembolsos", t,
                Map.of("monto", ENORME, "motivo", "Prueba")));
        // personal (PersonalController): una remuneración.
        rechazado("personal", "monto", () -> post_("/api/v1/personal/puestos/" + OTRO + "/remuneraciones", t,
                Map.of("monto", ENORME)));
        // precios (CuponesController): un cupón.
        rechazado("precios", "valor", () -> post_("/api/v1/cupones", t,
                Map.of("codigo", "ENORME", "tipo", "MONTO", "valor", ENORME)));
        // simuladores (SimuladoresController): una simulación de precio.
        rechazado("simuladores", "precio", () -> post_("/api/v1/simuladores/simulacion-precio", t,
                Map.of("productoIds", List.of(OTRO), "precio", ENORME)));
        // tienda web (ConfiguracionTiendaController): una zona de envío.
        rechazado("tiendaweb", "costoEnvio", () -> post_("/api/v1/tienda-web/zonas", t,
                Map.of("nombre", "Lejos", "costoEnvio", ENORME)));
    }

    @Test
    void parametroDecimal() {
        rechazado("parametros", "valor", () -> put_("/api/v1/parametros/TOLERANCIA_CAJA", e.token(),
                Map.of("valor", "1E-999999999")));
        assertThat(get_("/api/v1/parametros/TOLERANCIA_CAJA", e.token()).texto("valor"))
                .as("no cambia el parámetro").isEqualTo("0.00");
        // Un valor normal se sigue guardando.
        assertThat(put_("/api/v1/parametros/TOLERANCIA_CAJA", e.token(), Map.of("valor", "1.50")).estado())
                .isEqualTo(200);
    }

    @Test
    void archivoDeIngresoMasivo() {
        String almacen = get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
        MockMultipartFile archivo = new MockMultipartFile("archivo", "compra.csv", "text/csv",
                "codigo,cantidad,costo\nA-1,1E+999999999,1\nA-2,1,1E-999999999\n".getBytes(StandardCharsets.UTF_8));
        long inicio = System.nanoTime();
        Respuesta r = ejecutar(multipart("/api/v1/inventario/ingresos/csv").file(archivo).param("almacenId", almacen),
                e.token(), null);
        assertThat((System.nanoTime() - inicio) / 1_000_000).isLessThan(1000);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        JsonNode errores = r.cuerpo().path("errores");
        assertThat(errores).hasSize(2);
        assertThat(errores.get(0).path("linea").asInt()).isEqualTo(2);
        assertThat(errores.get(0).path("campo").asText()).isEqualTo("cantidad");
        assertThat(errores.get(0).path("mensaje").asText()).isEqualTo(NumeroFueraDeLimite.MENSAJE);
        assertThat(errores.get(1).path("linea").asInt()).isEqualTo(3);
        assertThat(errores.get(1).path("campo").asText()).isEqualTo("costo");
    }

    @Test
    void filtroDeReporte() {
        rechazado("reportes", "filtros[0].valor", () -> post_("/api/v1/reportes/vista-previa", e.token(),
                Map.of("fuente", "VENTAS_LINEAS", "definicion", Map.of(
                        "columnas", List.of(Map.of("codigo", "producto"), Map.of("codigo", "ventaNeta")),
                        "filtros", List.of(Map.of("campo", "ventaNeta", "operador", "MAYOR",
                                "valor", "1E+999999999"))))));
    }

    @Test
    void parametroDeLaUrl() {
        assertThatThrownBy(() -> conversion.convert("1E+999999999", BigDecimal.class))
                .isInstanceOf(ConversionFailedException.class)
                .hasRootCauseInstanceOf(NumeroFueraDeLimite.class);
        assertThat(conversion.convert("12.50", BigDecimal.class)).isEqualByComparingTo("12.50");
    }
}
