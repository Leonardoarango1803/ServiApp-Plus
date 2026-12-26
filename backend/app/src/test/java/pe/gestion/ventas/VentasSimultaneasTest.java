package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.PruebaPrecios;

/** Cambio corregir-ventas-simultaneas (issue #50): clientes, reporte del día y ventas usados a la vez. */
class VentasSimultaneasTest extends PruebaPrecios {

    private static final String COBROS = "/api/v1/cuentas-por-cobrar/cobros";
    private static final String REPORTES = VENTAS + "/reportes-diarios";

    private String cliente() {
        return exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI", "numeroDocumento",
                "45678912", "nombre", "Rosa Huamán")), 201).path("id").asText();
    }

    private Respuesta vender(String producto, int cantidad, String medio, String cliente) {
        Map<String, Object> v = new HashMap<>(Map.of("lineas", List.of(linea(producto, cantidad)),
                "pagos", List.of(pago(medio, cantidad))));
        if (cliente != null) v.put("clienteId", cliente);
        return post_(VENTAS, e.token(), v);
    }

    private void debe(String cliente, int monto) {
        assertThat(d(exigir(get_("/api/v1/clientes/" + cliente, e.token()), 200).path("saldo")))
                .isEqualByComparingTo(String.valueOf(monto));
    }

    private void quedan(String producto, int unidades) {
        assertThat((java.math.BigDecimal) filas(baseDe(e.id()), "SELECT sum(cantidad) AS n FROM stock WHERE producto_id = '"
                + producto + "'").get(0).get("n")).isEqualByComparingTo(String.valueOf(unidades));
    }

    // ---------- Cliente ----------

    @Test
    void editarElTelefonoDuranteUnCobro() throws Exception {
        String uni = producto("UNI", 1, 1, null, 1000);   // precio 1: la cantidad es el total
        String rosa = cliente();
        exigir(vender(uni, 100, "A_CUENTA", rosa), 201);
        List<Respuesta> r = aLaVez(fila("cliente", rosa), List.of(),
                () -> post_(COBROS, e.token(), Map.of("clienteId", rosa, "medioPago", "YAPE", "monto", 50)),
                () -> put_("/api/v1/clientes/" + rosa, e.token(), Map.of("nombre", "Rosa Huamán",
                        "telefono", "987654321", "activo", true)));
        exigir(r.get(0), 201);
        assertThat(exigir(r.get(1), 200).path("telefono").asText()).isEqualTo("987654321");
        debe(rosa, 50);
    }

    // ---------- Reporte del día ----------

    private Supplier<Respuesta> consumo(String empleado, int monto) {
        return () -> post_(VENTAS + "/consumos-personal", e.token(), Map.of("empleadoId", empleado, "monto", monto,
                "descripcion", "Blusa"));
    }

    private JsonNode reporte() {
        JsonNode lista = exigir(get_(REPORTES + "?desde=" + Fechas.hoy() + "&hasta=" + Fechas.hoy(), e.token()), 200);
        assertThat(lista).hasSize(1);
        return lista.get(0);
    }

    private String reporteDe(int efectivo) {
        return exigir(post_(REPORTES, e.token(), Map.of("total", efectivo,
                "pagos", List.of(pago("EFECTIVO", efectivo)))), 201).path("id").asText();
    }

    private void suma(String efectivo, String planilla, String total) {
        JsonNode r = reporte();
        if (efectivo != null) {
            assertThat(d(r.path("pagos").path("EFECTIVO"))).isEqualByComparingTo(efectivo);
        }
        assertThat(d(r.path("pagos").path("PLANILLA"))).isEqualByComparingTo(planilla);
        assertThat(d(r.path("total"))).isEqualByComparingTo(total);
    }

    @Test
    void dosConsumosALaVez() throws Exception {
        modoVentas("AMBOS");
        String anyi = empleado("Anyi", "40000002");
        String reporte = reporteDe(100);
        exigir(consumo(anyi, 10).get(), 201);
        for (Respuesta r : aLaVez(fila("reporte_diario", reporte), List.of(), consumo(anyi, 25), consumo(anyi, 40))) {
            exigir(r, 201);
        }
        suma("100", "75", "175");
        // Cada cambio guarda el estado que encontró.
        List<String> antes = elementos(reporte().path("historial")).stream()
                .map(h -> d(h.path("datosAnteriores").path("total")).stripTrailingZeros().toPlainString()).toList();
        assertThat(antes).containsExactlyInAnyOrder("100", "110", "135");
    }

    @Test
    void dosConsumosALaVezEnUnDiaSinReporte() throws Exception {
        modoVentas("AMBOS");
        String anyi = empleado("Anyi", "40000002");
        for (Respuesta r : aLaVez("LOCK TABLE reporte_diario IN SHARE ROW EXCLUSIVE MODE", List.of(),
                consumo(anyi, 25), consumo(anyi, 40))) {
            exigir(r, 201);
        }
        suma(null, "65", "65");
    }

    @Test
    void cierreDeCajaDuranteUnConsumo() throws Exception {
        modoVentas("REPORTE_DIARIO");
        String anyi = empleado("Anyi", "40000002");
        exigir(consumo(anyi, 10).get(), 201);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 0);
        List<Respuesta> r = aLaVez(fila("reporte_diario", reporte().path("id").asText()), List.of(),
                consumo(anyi, 25), () -> cerrar(e.token(), sesion, Map.of("contado", 300)));
        exigir(r.get(0), 201);
        exigir(r.get(1), 200);
        suma("300", "35", "335");
    }

    @Test
    void correccionDuranteUnConsumo() throws Exception {
        modoVentas("AMBOS");
        String anyi = empleado("Anyi", "40000002");
        String reporte = reporteDe(100);
        List<Respuesta> r = aLaVez(fila("reporte_diario", reporte), List.of(), consumo(anyi, 25),
                () -> put_(REPORTES + "/" + reporte, e.token(), Map.of("total", 80,
                        "pagos", List.of(pago("EFECTIVO", 80)))));
        exigir(r.get(0), 201);
        exigir(r.get(1), 200);
        suma("80", "25", "105");
    }

    // ---------- Orden de bloqueos ----------

    @Test
    void ventaYDevolucionDelMismoCliente() throws Exception {
        String uni = producto("UNI", 1, 1, null, 1000);
        String rosa = cliente();
        JsonNode venta = exigir(vender(uni, 100, "A_CUENTA", rosa), 201);
        String linea = venta.path("lineas").get(0).path("id").asText();
        List<Respuesta> r = aLaVez(fila("cliente", rosa), List.of(),
                () -> vender(uni, 30, "A_CUENTA", rosa),
                () -> post_(VENTAS + "/" + venta.path("id").asText() + "/devoluciones", e.token(), Map.of("motivo",
                        "Talla equivocada", "lineas", List.of(Map.of("lineaId", linea, "cantidad", 20)))));
        exigir(r.get(0), 201);
        exigir(r.get(1), 201);
        debe(rosa, 110);
        quedan(uni, 890);
    }

    @Test
    void ventaYAnulacionEnLaMismaCaja() throws Exception {
        String uni = producto("UNI", 1, 1, null, 1000);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 0);
        String venta = exigir(vender(uni, 100, "EFECTIVO", null), 201).path("id").asText();
        List<Respuesta> r = aLaVez(fila("caja_sesion", sesion), List.of(),
                () -> vender(uni, 30, "EFECTIVO", null),
                () -> post_(VENTAS + "/" + venta + "/anulacion", e.token(), Map.of("motivo", "Error")));
        exigir(r.get(0), 201);
        exigir(r.get(1), 200);
        quedan(uni, 970);
        assertThat(elementos(sesion(e.token(), sesion).path("movimientos")).stream()
                .map(m -> d(m.path("monto")).intValue() * ("EGRESO".equals(m.path("tipo").asText()) ? -1 : 1))
                .mapToInt(Integer::intValue).sum()).isEqualTo(30);
    }

    @Test
    void ventaYDevolucionEnLaMismaCaja() throws Exception {
        String uni = producto("UNI", 1, 1, null, 1000);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 0);
        JsonNode venta = exigir(vender(uni, 100, "EFECTIVO", null), 201);
        String linea = venta.path("lineas").get(0).path("id").asText();
        List<Respuesta> r = aLaVez(fila("caja_sesion", sesion), List.of(),
                () -> vender(uni, 30, "EFECTIVO", null),
                () -> post_(VENTAS + "/" + venta.path("id").asText() + "/devoluciones", e.token(), Map.of("motivo",
                        "Talla equivocada", "lineas", List.of(Map.of("lineaId", linea, "cantidad", 20)))));
        exigir(r.get(0), 201);
        exigir(r.get(1), 201);
        quedan(uni, 890);
    }
}
