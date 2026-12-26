package pe.gestion.inventario;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio no-redondear-cantidades-del-inventario (issue #34): una cantidad con más de 3 decimales, o un costo con más
 * de 4, da error en su línea y no mueve el stock.
 */
class DecimalesInventarioTest extends PruebaIntegracion {

    private static final String I = "/api/v1/inventario/";

    private EmpresaPrueba e;
    private String almacen;
    private String otro;
    private String martillo;

    private JsonNode ok(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isBetween(200, 299);
        return r.cuerpo();
    }

    private String crear(String url, Map<String, ?> cuerpo) {
        return ok(post_(url, e.token(), cuerpo)).path("id").asText();
    }

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
        String sede = null;
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) sede = s.path("id").asText();
        }
        almacen = crear("/api/v1/almacenes", Map.of("codigo", "ALM-D", "nombre", "D", "tipo", "SECUNDARIO", "sedeId", sede));
        otro = crear("/api/v1/almacenes", Map.of("codigo", "ALM-E", "nombre", "E", "tipo", "SECUNDARIO", "sedeId", sede));
        martillo = crear("/api/v1/productos", Map.of("codigo", "MART", "nombre", "Martillo", "unidad", "UND", "costo", 0,
                "precio", 10));
    }

    private static Map<String, Object> linea(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private Respuesta ingreso(List<Map<String, Object>> lineas) {
        return post_(I + "ingresos", e.token(), Map.of("almacenId", almacen, "motivo", "COMPRA", "lineas", lineas));
    }

    private Respuesta masivo(List<Map<String, Object>> lineas) {
        return post_(I + "ingresos/masivo", e.token(), Map.of("almacenId", almacen, "motivo", "COMPRA", "lineas", lineas));
    }

    private BigDecimal stock() {
        return new BigDecimal(ok(get_(I + "productos/" + martillo + "/stock", e.token())).path("total").asText());
    }

    private int movimientos() {
        return ok(get_(I + "productos/" + martillo + "/kardex", e.token())).size();
    }

    private String presentacion(String nombre, Object factor) {
        return crear("/api/v1/productos/" + martillo + "/presentaciones", Map.of("nombre", nombre, "factor", factor));
    }

    /** El rechazo es 422 LINEAS_INVALIDAS y trae, en este orden, los errores (línea, campo) indicados. */
    private static JsonNode rechazo(Respuesta r, Object... lineaYCampo) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("LINEAS_INVALIDAS");
        JsonNode errores = r.cuerpo().path("errores");
        assertThat(errores).as(errores.toString()).hasSize(lineaYCampo.length / 2);
        for (int i = 0; i < lineaYCampo.length; i += 2) {
            assertThat(errores.get(i / 2).path("linea").asInt()).isEqualTo(lineaYCampo[i]);
            assertThat(errores.get(i / 2).path("campo").asText()).isEqualTo(lineaYCampo[i + 1]);
        }
        return errores;
    }

    @Test
    void ingresoMasivoConCuatroDecimalesOQueQuedariaEnCero() {
        ok(ingreso(List.of(linea("productoId", martillo, "cantidad", 10, "costoUnitario", 2))));
        int antes = movimientos();
        JsonNode errores = rechazo(masivo(List.of(linea("codigo", "MART", "cantidad", 1),
                linea("codigo", "MART", "cantidad", new BigDecimal("1.2345")))), 2, "cantidad");
        assertThat(errores.get(0).path("mensaje").asText()).isEqualTo("Máximo 3 decimales");
        rechazo(masivo(List.of(linea("codigo", "MART", "cantidad", new BigDecimal("0.0004")))), 1, "cantidad");
        assertThat(stock()).isEqualByComparingTo("10");
        assertThat(movimientos()).isEqualTo(antes);
    }

    @Test
    void ingresoMasivoConTresLineasMalasLasReportaTodas() {
        rechazo(masivo(List.of(linea("codigo", "NO-EXISTE", "cantidad", 1),
                linea("codigo", "MART", "cantidad", new BigDecimal("2.0005")),
                linea("codigo", "MART", "cantidad", 1, "costoUnitario", new BigDecimal("2.50001")))),
                1, "codigo", 2, "cantidad", 3, "costoUnitario");
        assertThat(stock()).isEqualByComparingTo("0");
        assertThat(movimientos()).isZero();
    }

    @Test
    void cerosFinalesYPresentacionExactaEntran() {
        ok(ingreso(List.of(linea("productoId", martillo, "cantidad", new BigDecimal("1.5000"), "costoUnitario", 2))));
        assertThat(stock()).isEqualByComparingTo("1.5");
        String caja = presentacion("Caja", 12);
        ok(ingreso(List.of(linea("productoId", martillo, "presentacionId", caja, "cantidad", new BigDecimal("0.5"),
                "costoUnitario", 24))));
        assertThat(stock()).isEqualByComparingTo("7.5");
    }

    @Test
    void costoDeUnaCajaSeDivideYSeRedondea() {
        String caja = presentacion("Caja", 12);
        ok(ingreso(List.of(linea("productoId", martillo, "presentacionId", caja, "cantidad", 1,
                "costoUnitario", new BigDecimal("10.00")))));
        assertThat(stock()).isEqualByComparingTo("12");
        JsonNode kardex = ok(get_(I + "productos/" + martillo + "/kardex", e.token()));
        assertThat(new BigDecimal(kardex.get(kardex.size() - 1).path("costoUnitario").asText()))
                .isEqualByComparingTo("0.8333");
    }

    @Test
    void presentacionQueDaDecimalesDeMasSeRechaza() {
        ok(ingreso(List.of(linea("productoId", martillo, "cantidad", 10, "costoUnitario", 2))));
        String tercio = presentacion("Tercio", new BigDecimal("0.333"));
        JsonNode errores = rechazo(post_(I + "salidas", e.token(), Map.of("almacenId", almacen, "motivo", "MERMA",
                "lineas", List.of(linea("productoId", martillo, "presentacionId", tercio,
                        "cantidad", new BigDecimal("0.5"))))), 1, "cantidad");
        assertThat(errores.get(0).path("mensaje").asText()).contains("0.1665");
        assertThat(stock()).isEqualByComparingTo("10");
    }

    @Test
    void conteoTransferenciaYCostoConDecimalesDeMas() {
        ok(ingreso(List.of(linea("productoId", martillo, "cantidad", 10, "costoUnitario", 2))));
        int antes = movimientos();
        rechazo(post_(I + "ajustes", e.token(), Map.of("almacenId", almacen, "motivo", "CONTEO", "conteos",
                List.of(Map.of("productoId", martillo, "cantidadContada", new BigDecimal("7.1234"))))),
                1, "cantidadContada");
        rechazo(post_(I + "transferencias", e.token(), Map.of("origenAlmacenId", almacen, "destinoAlmacenId", otro,
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", new BigDecimal("1.2345"))))), 1, "cantidad");
        rechazo(ingreso(List.of(linea("productoId", martillo, "cantidad", 1, "costoUnitario",
                new BigDecimal("2.50001")))), 1, "costoUnitario");
        assertThat(stock()).isEqualByComparingTo("10");
        assertThat(movimientos()).isEqualTo(antes);
    }

    /**
     * Revisión de seguridad: el mensaje no escribe una cantidad con muchos decimales. El JSON ya acota la escala a 30
     * (`NumerosAcotados`); con 1E-30 por una caja de 12 el mensaje usa el texto general.
     */
    @Test
    void escalaEnormeSeRechazaSinEscribirElNumero() {
        ok(ingreso(List.of(linea("productoId", martillo, "cantidad", 10, "costoUnitario", 2))));
        String caja = presentacion("Caja", 12);
        JsonNode errores = rechazo(post_(I + "salidas", e.token(), Map.of("almacenId", almacen, "motivo", "MERMA",
                "lineas", List.of(linea("productoId", martillo, "presentacionId", caja,
                        "cantidad", new BigDecimal("1E-30"))))), 1, "cantidad");
        assertThat(errores.get(0).path("mensaje").asText()).isEqualTo("Máximo 3 decimales");
        assertThat(stock()).isEqualByComparingTo("10");
    }
}
