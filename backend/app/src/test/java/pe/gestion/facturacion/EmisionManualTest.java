package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.util.RawValue;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio facturacion-electronica-sunat, tarea 5.3: emisión manual de boletas y facturas con las mismas reglas e
 * importes, fecha dentro del plazo, unidad SUNAT y sin efectos en stock, caja, cuentas ni reportes.
 */
class EmisionManualTest extends PruebaFacturacion {

    private static Map<String, Object> clienteRucManual(String nombre) {
        return Map.of("tipoDocumento", "RUC", "numeroDocumento", RUC_CLIENTE, "nombre", nombre);
    }

    private static Map<String, Object> lineaManual(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private Map<String, Object> manual(String tipo, Object fecha, Map<String, Object> cliente,
                                       List<Map<String, Object>> lineas) {
        Map<String, Object> m = new HashMap<>(Map.of("sedeId", principal, "tipo", tipo, "lineas", lineas));
        if (fecha != null) m.put("fecha", fecha.toString());
        if (cliente != null) m.put("cliente", cliente);
        return m;
    }

    private long contar(String tabla) {
        return (Long) filas(base(), "SELECT count(*) AS n FROM " + tabla).get(0).get("n");
    }

    @Test
    void tiendaEnModoDeReporteDiario() {
        String polo = producto("POLO", 10, 35, null, 20);
        modoVentas("REPORTE_DIARIO");
        String sesion = abrirOk(e.token(), caja("C1"), 100);
        Map<String, Long> antes = new HashMap<>();
        for (String t : List.of("venta", "movimiento", "caja_movimiento", "cuenta_cobrar", "reporte_diario")) {
            antes.put(t, contar(t));
        }
        BigDecimal stockAntes = d(stock(polo).path("total"));

        JsonNode f = exigir(post_(COMPROBANTES, e.token(), manual("FACTURA", Fechas.hoy(),
                clienteRucManual("Ferretería Sur SAC"), List.of(lineaManual("productoId", polo, "cantidad", 2,
                        "precio", 35)))), 201);
        assertThat(f.path("tipo").asText()).isEqualTo("FACTURA");
        assertThat(f.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(f.path("origen").asText()).isEqualTo("MANUAL");
        assertThat(f.path("ventaId").isNull() || f.path("ventaId").isMissingNode()).isTrue();
        assertThat(f.path("total").decimalValue()).isEqualByComparingTo("70.00");
        assertThat(f.path("numeroCompleto").asText()).isEqualTo("F001-1");
        assertThat(f.path("clienteTipoDocumento").asText()).isEqualTo("6");
        List<Map<String, Object>> ls = lineasDe(f.path("id").asText());
        assertThat(ls).hasSize(1);
        // Código, descripción, unidad y afectación del catálogo.
        assertThat(ls.get(0).get("codigo")).isEqualTo("POLO");
        assertThat(ls.get(0).get("descripcion")).isEqualTo("Producto POLO");
        assertThat(ls.get(0).get("unidad_sunat")).isEqualTo("NIU");
        assertThat(ls.get(0).get("afectacion")).isEqualTo("GRAVADO");
        assertThat(ls.get(0).get("producto_id").toString()).isEqualTo(polo);
        assertThat(new BigDecimal(ls.get(0).get("importe").toString())).isEqualByComparingTo("70.00");

        // Ni stock, ni caja, ni ventas, cuentas por cobrar o reporte diario cambian.
        assertThat(d(stock(polo).path("total"))).isEqualByComparingTo(stockAntes);
        antes.forEach((t, n) -> assertThat(contar(t)).as(t).isEqualTo(n));
        assertThat(sesion(e.token(), sesion).path("movimientos")).isEmpty();
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("100");

        // Auditoría de la emisión manual.
        List<Map<String, Object>> a = filas(base(), "SELECT recurso_id, sede_id FROM auditoria WHERE accion = "
                + "'FACTURACION.COMPROBANTE_EMITIDO'");
        assertThat(a).hasSize(1);
        assertThat(a.get(0).get("recurso_id")).isEqualTo(f.path("id").asText());
        assertThat(a.get(0).get("sede_id").toString()).isEqualTo(principal);
    }

    @Test
    void fechaFutura() {
        Respuesta r = post_(COMPROBANTES, e.token(), manual("BOLETA", Fechas.hoy().plusDays(1), null,
                List.of(lineaManual("descripcion", "Servicio de costura", "cantidad", 1, "precio", 20))));
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.codigo()).isEqualTo("VALIDACION");
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("fecha");
        assertThat(filas(base(), "SELECT id FROM comprobante")).isEmpty();
    }

    @Test
    void fechaFueraDelPlazoDeEnvio() {
        Respuesta r = post_(COMPROBANTES, e.token(), manual("BOLETA", Fechas.hoy().minusDays(4), null,
                List.of(lineaManual("descripcion", "Servicio de costura", "cantidad", 1, "precio", 20))));
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("FUERA_DE_PLAZO");
        // Hace 3 días todavía está en plazo.
        JsonNode b = exigir(post_(COMPROBANTES, e.token(), manual("BOLETA", Fechas.hoy().minusDays(3), null,
                List.of(lineaManual("descripcion", "Servicio de costura", "cantidad", 1, "precio", 20)))), 201);
        assertThat(b.path("fechaEmision").asText()).isEqualTo(Fechas.hoy().minusDays(3).toString());
        assertThat(b.path("clienteNombre").asText()).isEqualTo("Clientes varios");
    }

    @Test
    void mismasReglasQueUnaVenta() {
        Map<String, Object> dni = Map.of("tipoDocumento", "DNI", "numeroDocumento", "40111222", "nombre", "Ana Díaz");
        Respuesta sinRuc = post_(COMPROBANTES, e.token(), manual("FACTURA", null, dni,
                List.of(lineaManual("descripcion", "Polo", "cantidad", 1, "precio", 35))));
        assertThat(sinRuc.estado()).isEqualTo(422);
        assertThat(sinRuc.codigo()).isEqualTo("CLIENTE_SIN_RUC");
        Respuesta grande = post_(COMPROBANTES, e.token(), manual("BOLETA", null, null,
                List.of(lineaManual("descripcion", "Casaca", "cantidad", 2, "precio", 425))));
        assertThat(grande.codigo()).isEqualTo("COMPRADOR_REQUERIDO");
        regimen("NRUS", Fechas.hoy().withDayOfMonth(1));
        Respuesta nrus = post_(COMPROBANTES, e.token(), manual("FACTURA", null, clienteRucManual("Ferretería Sur SAC"),
                List.of(lineaManual("descripcion", "Polo", "cantidad", 1, "precio", 35))));
        assertThat(nrus.codigo()).isEqualTo("FACTURA_NO_PERMITIDA");
        assertThat(filas(base(), "SELECT id FROM comprobante")).isEmpty();
        // Con comprador, la boleta grande sale.
        JsonNode b = exigir(post_(COMPROBANTES, e.token(), manual("BOLETA", null, dni,
                List.of(lineaManual("descripcion", "Casaca", "cantidad", 2, "precio", 425)))), 201);
        assertThat(b.path("total").decimalValue()).isEqualByComparingTo("850.00");
        assertThat(b.path("clienteTipoDocumento").asText()).isEqualTo("1");
    }

    @Test
    void ventaPorKilosYAfectacion() {
        unidad("KG", "Kilo", "KGM");
        JsonNode b = exigir(post_(COMPROBANTES, e.token(), manual("BOLETA", null, null, List.of(
                lineaManual("descripcion", "Arroz", "unidad", "KG", "cantidad", new BigDecimal("1.5"),
                        "precio", new BigDecimal("4.20"), "afectacion", "EXONERADO"),
                lineaManual("descripcion", "Gaseosa", "cantidad", 1, "precio", new BigDecimal("5.90")),
                lineaManual("descripcion", "Delivery", "unidad", "ZZ", "cantidad", 1, "precio", 5)))), 201);
        assertThat(b.path("exoneradas").decimalValue()).isEqualByComparingTo("6.30");
        assertThat(b.path("gravadas").decimalValue()).isEqualByComparingTo("9.24");
        assertThat(b.path("igv").decimalValue()).isEqualByComparingTo("1.66");
        assertThat(b.path("total").decimalValue()).isEqualByComparingTo("17.20");
        List<Map<String, Object>> ls = lineasDe(b.path("id").asText());
        assertThat(ls).extracting(l -> l.get("unidad_sunat")).containsExactly("KGM", "NIU", "ZZ");
        assertThat(new BigDecimal(ls.get(0).get("cantidad").toString())).isEqualByComparingTo("1.5");
        assertThat(ls.get(0).get("codigo_afectacion")).isEqualTo("20");
        assertThat(ls.get(1).get("afectacion")).isEqualTo("GRAVADO");
    }

    @Test
    void validaciones() {
        Map<String, Object> l = lineaManual("descripcion", "Polo", "cantidad", 1, "precio", 35);
        record Caso(Map<String, Object> cuerpo, String campo) {}
        List<Caso> casos = List.of(
                new Caso(manual("NOTA", null, null, List.of(l)), "tipo"),
                new Caso(manual("BOLETA", null, null, List.of()), "lineas"),
                new Caso(manual("BOLETA", null, null, List.of(lineaManual("descripcion", "Polo", "cantidad", 0,
                        "precio", 1))), "lineas[0].cantidad"),
                new Caso(manual("BOLETA", null, null, List.of(lineaManual("descripcion", "Polo", "cantidad", 1,
                        "precio", -1))), "lineas[0].precio"),
                new Caso(manual("BOLETA", null, null, List.of(lineaManual("cantidad", 1, "precio", 1))),
                        "lineas[0].descripcion"),
                new Caso(manual("BOLETA", null, null, List.of(lineaManual("descripcion", "Polo", "cantidad", 1,
                        "precio", 1, "afectacion", "OTRA"))), "lineas[0].afectacion"),
                new Caso(manual("BOLETA", null, null, List.of(lineaManual("descripcion", "Polo", "cantidad", 1,
                        "precio", 1, "unidad", "kilogramos"))), "lineas[0].unidad"),
                new Caso(manual("BOLETA", null, Map.of("tipoDocumento", "LIBRETA", "numeroDocumento", "1",
                        "nombre", "X"), List.of(l)), "cliente.tipoDocumento"),
                // Exponentes enormes (escala negativa): se rechazan antes de redondear, sin consumir CPU ni memoria.
                new Caso(manual("BOLETA", null, null, List.of(lineaManual("descripcion", "Polo", "cantidad",
                        new RawValue("1E+999999999"), "precio", 1))), "lineas[0].cantidad"),
                new Caso(manual("BOLETA", null, null, List.of(lineaManual("descripcion", "Polo", "cantidad", 1,
                        "precio", new RawValue("1E+999999999")))), "lineas[0].precio"),
                new Caso(manual("BOLETA", null, null, List.of(lineaManual("descripcion", "Polo", "cantidad", 1,
                        "precio", new RawValue("1E-999999999")))), "lineas[0].precio"),
                new Caso(manual("BOLETA", null, null, List.of(lineaManual("descripcion", "Polo", "cantidad",
                        new BigDecimal("99999999999"), "precio", 100))), "lineas[0].precio"));
        for (Caso c : casos) {
            Respuesta r = post_(COMPROBANTES, e.token(), c.cuerpo());
            assertThat(r.estado()).as(c.campo() + " " + r.cuerpo()).isEqualTo(400);
            assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo(c.campo());
        }
        // Sin FACTURACION:EMITIR, 403.
        String cajero = usuario("Cajero", java.util.Set.of("VENTAS:VER", "VENTAS:CREAR"));
        assertThat(post_(COMPROBANTES, cajero, manual("BOLETA", null, null, List.of(l))).estado()).isEqualTo(403);
        // Sin serie de facturas, 422 SIN_SERIE.
        exigir(put_(SERIES + "/" + series.get("F001"), e.token(), Map.of("activa", false)), 200);
        Respuesta sinSerie = post_(COMPROBANTES, e.token(), manual("FACTURA", null,
                clienteRucManual("Ferretería Sur SAC"), List.of(l)));
        assertThat(sinSerie.estado()).isEqualTo(422);
        assertThat(sinSerie.codigo()).isEqualTo("SIN_SERIE");
    }
}
