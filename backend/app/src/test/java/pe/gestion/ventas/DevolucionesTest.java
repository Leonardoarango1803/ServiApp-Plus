package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.pagos.PruebaPagos;

/**
 * Cambio facturacion-electronica-sunat, tareas 7.2 y 7.3: devolución parcial de una venta (cantidades, stock,
 * reembolso a cuenta, en efectivo o pendiente en línea, estado DEVUELTA y anulación de lo que queda) y las devoluciones
 * en los reportes de ventas por su fecha.
 */
class DevolucionesTest extends PruebaPagos {

    private static final String SIN_HOST = "https://api.plataforma.test";

    private String polo;

    private void preparar() {
        polo = producto("POLO", 20, new BigDecimal("35"), null, 10);
    }

    private JsonNode venta(String token, Object cantidad, List<Map<String, Object>> pagos, Map<String, Object> extra) {
        Map<String, Object> v = new HashMap<>(Map.of("lineas", List.of(linea(polo, cantidad)), "pagos", pagos));
        if (extra != null) v.putAll(extra);
        return exigir(post_(VENTAS, token, v), 201);
    }

    private static String lineaId(JsonNode venta) {
        return venta.path("lineas").get(0).path("id").asText();
    }

    private Respuesta devolver(String token, String ventaId, String lineaId, Object cantidad, Object... extra) {
        Map<String, Object> d = new HashMap<>(Map.of("motivo", "Talla equivocada",
                "lineas", List.of(Map.of("lineaId", lineaId, "cantidad", cantidad))));
        for (int i = 0; i < extra.length; i += 2) d.put((String) extra[i], extra[i + 1]);
        return post_(VENTAS + "/" + ventaId + "/devoluciones", token, d);
    }

    private List<JsonNode> movimientos(String sesion) {
        List<JsonNode> r = new ArrayList<>();
        sesion(e.token(), sesion).path("movimientos").forEach(r::add);
        return r;
    }

    private List<JsonNode> deOrigen(String sesion, String origen) {
        return movimientos(sesion).stream().filter(m -> origen.equals(m.path("origen").asText())).toList();
    }

    private JsonNode consultar(String ventaId) {
        return exigir(get_(VENTAS + "/" + ventaId, e.token()), 200);
    }

    private List<Map<String, Object>> acciones(String codigo) {
        return filas(baseDe(e.id()), "SELECT recurso_id, sede_id::text AS sede, cambios::text AS cambios, "
                + "detalle::text AS detalle FROM auditoria WHERE accion = '" + codigo + "' ORDER BY fecha");
    }

    private JsonNode json(Object texto) {
        try {
            return mapper.readTree(String.valueOf(texto));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void devolucionEnEfectivo() {
        preparar();
        String cajero = cajero("Rosa");
        String sesion = abrirOk(cajero, caja("C1"), 100);
        JsonNode v = venta(cajero, 3, List.of(pago("EFECTIVO", 105)), null);
        assertThat(stockTienda(polo)).isEqualByComparingTo("7");

        Respuesta r = devolver(cajero, v.path("id").asText(), lineaId(v), 1);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(r.decimal("total")).isEqualByComparingTo("35");
        assertThat(r.decimal("efectivo")).isEqualByComparingTo("35");
        assertThat(r.decimal("aCuenta")).isEqualByComparingTo("0");
        assertThat(r.texto("cajaSesionId")).isEqualTo(sesion);
        assertThat(r.texto("estadoVenta")).isEqualTo("CONFIRMADA");
        assertThat(r.cuerpo().hasNonNull("aviso")).isFalse();

        // El stock del polo sube en 1 y la sesión del cajero registra el egreso con referencia a la devolución.
        assertThat(stockTienda(polo)).isEqualByComparingTo("8");
        List<JsonNode> egresos = deOrigen(sesion, "DEVOLUCION_VENTA");
        assertThat(egresos).hasSize(1);
        assertThat(egresos.get(0).path("tipo").asText()).isEqualTo("EGRESO");
        assertThat(egresos.get(0).path("efectivo").asBoolean()).isTrue();
        assertThat(d(egresos.get(0).path("monto"))).isEqualByComparingTo("35");
        assertThat(egresos.get(0).path("referenciaId").asText()).isEqualTo(r.texto("id"));
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("170");

        // La venta conserva sus líneas y muestra lo devuelto.
        JsonNode venta = consultar(v.path("id").asText());
        assertThat(venta.path("estado").asText()).isEqualTo("CONFIRMADA");
        assertThat(venta.path("total").decimalValue()).isEqualByComparingTo("105");
        assertThat(venta.path("lineas").get(0).path("cantidad").decimalValue()).isEqualByComparingTo("3");
        assertThat(venta.path("lineas").get(0).path("cantidadDevuelta").decimalValue()).isEqualByComparingTo("1");
        assertThat(venta.path("devoluciones")).hasSize(1);
        assertThat(venta.path("devoluciones").get(0).path("motivo").asText()).isEqualTo("Talla equivocada");

        // Auditoría VENTAS.VENTA_DEVUELTA con número, total, líneas y motivo.
        List<Map<String, Object>> auditadas = acciones("VENTAS.VENTA_DEVUELTA");
        assertThat(auditadas).hasSize(1);
        assertThat(auditadas.get(0).get("recurso_id")).isEqualTo(v.path("id").asText());
        JsonNode detalle = json(auditadas.get(0).get("detalle"));
        assertThat(detalle.path("numero").asLong()).isEqualTo(v.path("numero").asLong());
        assertThat(detalle.path("total").decimalValue()).isEqualByComparingTo("35");
        assertThat(detalle.path("motivo").asText()).isEqualTo("Talla equivocada");
        assertThat(detalle.path("lineas")).hasSize(1);
        assertThat(detalle.path("lineas").get(0).path("cantidad").decimalValue()).isEqualByComparingTo("1");
    }

    @Test
    void cantidadMayorALoVendido() {
        preparar();
        JsonNode v = venta(e.token(), 3, List.of(pago("EFECTIVO", 105)), null);
        String id = v.path("id").asText();
        assertThat(devolver(e.token(), id, lineaId(v), 1).estado()).isEqualTo(201);

        Respuesta r = devolver(e.token(), id, lineaId(v), 3);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("CANTIDAD_EXCEDE_VENDIDO");
        assertThat(r.decimal("disponible")).isEqualByComparingTo("2");
        assertThat(stockTienda(polo)).isEqualByComparingTo("8");

        // Validaciones: motivo obligatorio, cantidad positiva y línea de la venta.
        Respuesta sinMotivo = devolver(e.token(), id, lineaId(v), 1, "motivo", " ");
        assertThat(sinMotivo.estado()).isEqualTo(400);
        assertThat(sinMotivo.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("motivo");
        assertThat(devolver(e.token(), id, lineaId(v), 0).estado()).isEqualTo(400);
        JsonNode otra = venta(e.token(), 1, List.of(pago("EFECTIVO", 35)), null);
        assertThat(devolver(e.token(), id, lineaId(otra), 1).estado()).isEqualTo(400);
        // Sin el permiso VENTAS:ANULAR no se devuelve.
        String vendedor = usuario("Vendedor", java.util.Set.of("VENTAS:VER", "VENTAS:CREAR"));
        assertThat(devolver(vendedor, id, lineaId(v), 1).estado()).isEqualTo(403);
        assertThat(stockTienda(polo)).isEqualByComparingTo("7");
    }

    @Test
    void elStockNoVuelveAUnAlmacenDeOtraSede() {
        preparar();
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        String norte = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Norte")), 201)
                .path("id").asText();
        String tiendaNorte = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "T-NOR",
                "nombre", "Tienda Norte", "tipo", "TIENDA", "sedeId", norte)), 201).path("id").asText();
        JsonNode v = venta(e.token(), 2, List.of(pago("EFECTIVO", 70)), null);

        Respuesta r = devolver(e.token(), v.path("id").asText(), lineaId(v), 1, "almacenId", tiendaNorte);
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("almacenId");
        assertThat(stockTienda(polo)).isEqualByComparingTo("8");
        assertThat(consultar(v.path("id").asText()).path("devoluciones")).isEmpty();
    }

    @Test
    void devolucionDeUnaVentaACuenta() {
        String producto = producto("UNI", 1, 10, null, 100);
        polo = producto;
        String cliente = exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI",
                "numeroDocumento", "41222333", "nombre", "Luis Quispe")), 201).path("id").asText();
        String sesion = abrirOk(e.token(), caja("C1"), 100);
        JsonNode v = venta(e.token(), 8, List.of(pago("A_CUENTA", 80)), Map.of("clienteId", cliente));

        Respuesta r = devolver(e.token(), v.path("id").asText(), lineaId(v), 5);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(r.decimal("total")).isEqualByComparingTo("50");
        assertThat(r.decimal("aCuenta")).isEqualByComparingTo("50");
        assertThat(r.decimal("efectivo")).isEqualByComparingTo("0");

        // El saldo del documento y el del cliente bajan en 50; no hay egreso de caja.
        JsonNode docs = exigir(get_("/api/v1/cuentas-por-cobrar/documentos?clienteId=" + cliente, e.token()), 200);
        assertThat(docs).hasSize(1);
        assertThat(docs.get(0).path("saldo").decimalValue()).isEqualByComparingTo("30");
        assertThat(docs.get(0).path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(d(get_("/api/v1/clientes/" + cliente, e.token()).cuerpo().path("saldo")))
                .isEqualByComparingTo("30");
        assertThat(deOrigen(sesion, "DEVOLUCION_VENTA")).isEmpty();
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("100");
        assertThat(stockTienda(producto)).isEqualByComparingTo("97");

        // Con un cobro de 20, solo queda 10 por reducir: lo demás sale en efectivo.
        exigir(post_("/api/v1/cuentas-por-cobrar/cobros", e.token(), Map.of("clienteId", cliente,
                "medioPago", "EFECTIVO", "monto", 20)), 201);
        Respuesta resto = devolver(e.token(), v.path("id").asText(), lineaId(v), 3);
        assertThat(resto.decimal("total")).isEqualByComparingTo("30");
        assertThat(resto.decimal("aCuenta")).isEqualByComparingTo("10");
        assertThat(resto.decimal("efectivo")).isEqualByComparingTo("20");
        assertThat(resto.texto("estadoVenta")).isEqualTo("DEVUELTA");
        assertThat(d(get_("/api/v1/clientes/" + cliente, e.token()).cuerpo().path("saldo")))
                .isEqualByComparingTo("0");
        assertThat(deOrigen(sesion, "DEVOLUCION_VENTA")).hasSize(1);
    }

    @Test
    void devolverTodoDejaLaVentaDevuelta() {
        preparar();
        crearCupon("UNO", "MONTO", 1, Map.of());
        Map<String, Object> pedido = venta(List.of(linea(polo, 3)), "UNO", 104);
        JsonNode v = exigir(post_(VENTAS, e.token(), pedido), 201);
        assertThat(v.path("total").decimalValue()).isEqualByComparingTo("104");
        String id = v.path("id").asText();

        BigDecimal devuelto = BigDecimal.ZERO;
        for (int i = 0; i < 3; i++) {
            Respuesta r = devolver(e.token(), id, lineaId(v), 1);
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
            devuelto = devuelto.add(r.decimal("total"));
            assertThat(r.texto("estadoVenta")).isEqualTo(i < 2 ? "CONFIRMADA" : "DEVUELTA");
        }
        // Las tres devoluciones de la línea completa suman exactamente su importe neto.
        assertThat(devuelto).isEqualByComparingTo("104");
        assertThat(consultar(id).path("estado").asText()).isEqualTo("DEVUELTA");
        assertThat(stockTienda(polo)).isEqualByComparingTo("10");
        assertThat(devolver(e.token(), id, lineaId(v), 1).estado()).isEqualTo(409);
        assertThat(post_(VENTAS + "/" + id + "/anulacion", e.token(), Map.of("motivo", "x")).estado())
                .isEqualTo(409);
    }

    @Test
    void anularDespuesDeUnaDevolucionParcialSoloAnulaLoQueQueda() {
        preparar();
        String sesion = abrirOk(e.token(), caja("C1"), 100);
        JsonNode v = venta(e.token(), 3, List.of(pago("EFECTIVO", 105)), null);
        String id = v.path("id").asText();
        exigir(devolver(e.token(), id, lineaId(v), 1), 201);
        assertThat(stockTienda(polo)).isEqualByComparingTo("8");

        JsonNode anulada = exigir(post_(VENTAS + "/" + id + "/anulacion", e.token(), Map.of("motivo", "Error")), 200);
        assertThat(anulada.path("estado").asText()).isEqualTo("ANULADA");
        assertThat(stockTienda(polo)).isEqualByComparingTo("10");
        List<JsonNode> anulacion = deOrigen(sesion, "ANULACION_VENTA");
        assertThat(anulacion).hasSize(1);
        assertThat(d(anulacion.get(0).path("monto"))).isEqualByComparingTo("70");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("100");
        assertThat(devolver(e.token(), id, lineaId(v), 1).estado()).isEqualTo(409);
    }

    /** El cliente abre la página de la pasarela simulada y elige el resultado. */
    private void pagar(String urlPago, String resultado) throws Exception {
        String ruta = urlPago.replace(SIN_HOST, "");
        assertThat(mvc.perform(get(ruta)).andReturn().getResponse().getStatus()).isEqualTo(200);
        MvcResult r = mvc.perform(post(ruta + "/resultado").param("resultado", resultado)).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(303);
    }

    @Test
    void ventaPagadaEnLineaAvisaQueElReembolsoVaAparte() throws Exception {
        String gaseosa = producto("GASEOSA", 10, new BigDecimal("20.40"), null, 9);
        tiendaLista(gaseosa, "modoReserva", "SIN_RESERVA", "pagoEnLinea", true, "minutosPago", 30);
        cuentaActiva();
        JsonNode registro = registrarOk(pedido("WEB", List.of(lineaPedido(gaseosa, 3)), delivery(), "69.20",
                "medioPago", "PAGO_EN_LINEA"));
        pagar(registro.path("pago").path("urlPago").asText(), "APROBADO");
        assertThat(entregarUltima()).isEqualTo(200);
        String pedido = idPedido(registro.path("numero").asText());
        String sesion = abrirOk(e.token(), caja("C1"), 100);
        String ventaId = exigir(post_(PW + "/" + pedido + "/entrega", e.token(), Map.of()), 200)
                .path("ventaId").asText();
        JsonNode venta = consultar(ventaId);
        assertThat(venta.path("pagos").get(0).path("medioPago").asText()).isEqualTo("PAGO_EN_LINEA");

        Respuesta r = devolver(e.token(), ventaId, lineaId(venta), 1);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(r.decimal("total")).isEqualByComparingTo("20.40");
        assertThat(r.decimal("efectivo")).isEqualByComparingTo("0");
        assertThat(r.texto("aviso")).contains("reembolso");
        assertThat(deOrigen(sesion, "DEVOLUCION_VENTA")).isEmpty();
        assertThat(stockTienda(gaseosa)).isEqualByComparingTo("7");
    }

    @Test
    void reporteDelDiaDeLaDevolucion() {
        preparar();
        JsonNode v = venta(e.token(), 3, List.of(pago("EFECTIVO", 105)), null);
        String id = v.path("id").asText();
        fechaVenta(id, LocalDate.parse("2027-03-10"));
        String dev = exigir(devolver(e.token(), id, lineaId(v), 1), 201).path("id").asText();
        sql(baseDe(e.id()), "UPDATE venta_devolucion SET fecha_hora = TIMESTAMP '2027-03-12 12:00:00' AT TIME ZONE "
                + "'America/Lima' WHERE id = '" + dev + "'");

        // El resumen del 2027-03-12 resta 35.00; el del 2027-03-10 sigue con la venta entera.
        JsonNode delDia = exigir(get_(VENTAS + "/resumen?desde=2027-03-12&hasta=2027-03-12", e.token()), 200);
        assertThat(delDia.path("total").decimalValue()).isEqualByComparingTo("-35");
        assertThat(delDia.path("dias")).hasSize(1);
        assertThat(delDia.path("dias").get(0).path("devoluciones").decimalValue()).isEqualByComparingTo("35");
        assertThat(delDia.path("porMedioPago").path("EFECTIVO").decimalValue()).isEqualByComparingTo("-35");
        assertThat(delDia.path("porCanal").path("MOSTRADOR").decimalValue()).isEqualByComparingTo("-35");
        JsonNode rango = exigir(get_(VENTAS + "/resumen?desde=2027-03-10&hasta=2027-03-12", e.token()), 200);
        assertThat(rango.path("total").decimalValue()).isEqualByComparingTo("70");
        assertThat(rango.path("dias").get(0).path("fecha").asText()).isEqualTo("2027-03-10");
        assertThat(rango.path("dias").get(0).path("total").decimalValue()).isEqualByComparingTo("105");

        // La venta del 2027-03-10 muestra 1 polo devuelto.
        assertThat(consultar(id).path("lineas").get(0).path("cantidadDevuelta").decimalValue())
                .isEqualByComparingTo("1");

        // Las vistas de reportes: la línea devuelta resta en su fecha y la venta sigue en la suya.
        String base = baseDe(e.id());
        assertThat(new BigDecimal(filas(base, "SELECT sum(venta_neta) AS s FROM rpt_ventas_lineas "
                + "WHERE fecha = DATE '2027-03-12'").get(0).get("s").toString())).isEqualByComparingTo("-35");
        assertThat(new BigDecimal(filas(base, "SELECT sum(venta_neta) AS s FROM rpt_ventas_lineas "
                + "WHERE fecha = DATE '2027-03-10'").get(0).get("s").toString())).isEqualByComparingTo("105");
        Map<String, Object> linea = filas(base, "SELECT tipo, cantidad, costo FROM rpt_ventas_lineas "
                + "WHERE fecha = DATE '2027-03-12'").get(0);
        assertThat(linea.get("tipo")).isEqualTo("DEVOLUCION");
        assertThat(new BigDecimal(linea.get("cantidad").toString())).isEqualByComparingTo("-1");
        assertThat(new BigDecimal(linea.get("costo").toString())).isEqualByComparingTo("-20");
        Map<String, Object> devuelta = filas(base, "SELECT fecha, fecha_venta, cantidad, importe, estado_venta "
                + "FROM rpt_ventas_devoluciones").get(0);
        assertThat(devuelta.get("fecha").toString()).isEqualTo("2027-03-12");
        assertThat(devuelta.get("fecha_venta").toString()).isEqualTo("2027-03-10");
        assertThat(new BigDecimal(devuelta.get("importe").toString())).isEqualByComparingTo("35");
        assertThat(new BigDecimal(filas(base, "SELECT devuelto FROM rpt_ventas").get(0).get("devuelto").toString()))
                .isEqualByComparingTo("35");
        // La fuente de reportes de devoluciones.
        JsonNode fuente = exigir(post_("/api/v1/reportes/vista-previa", e.token(), Map.of("fuente",
                "VENTAS_DEVOLUCIONES", "definicion", Map.of("columnas", List.of(Map.of("codigo", "fecha"),
                        Map.of("codigo", "importe"))))), 200);
        assertThat(fuente.path("totalFilas").asInt()).isEqualTo(1);
    }

    // ---------- Cambio no-redondear-cantidades-del-inventario (issue #34) ----------

    @Test
    void devolucionQueQuedariaEnCeroSeRechaza() {
        preparar();
        JsonNode v = venta(e.token(), 3, List.of(pago("EFECTIVO", 105)), null);
        Respuesta r = devolver(e.token(), v.path("id").asText(), lineaId(v), new BigDecimal("0.0004"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(400);
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("lineas");
        assertThat(stockTienda(polo)).isEqualByComparingTo("7");
        assertThat(consultar(v.path("id").asText()).path("estado").asText()).isEqualTo("CONFIRMADA");
    }

    @Test
    void devolucionYAnulacionConCostoPorUnidadNoExacto() {
        // Una caja de 12 a 10.00: la unidad cuesta 0.8333 y la devolución calcula su costo con más decimales (D3).
        String clavo = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "CLAVO", "nombre", "Clavo",
                "unidad", "UND", "costo", 0, "precio", 1)), 201).path("id").asText();
        String caja = exigir(post_("/api/v1/productos/" + clavo + "/presentaciones", e.token(),
                Map.of("nombre", "Caja", "factor", 12)), 201).path("id").asText();
        exigir(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tienda, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", clavo, "presentacionId", caja, "cantidad", 1,
                        "costoUnitario", new BigDecimal("10.00"))))), 201);
        JsonNode v = exigir(post_(VENTAS, e.token(), Map.of("lineas", List.of(linea(clavo, 3)),
                "pagos", List.of(pago("EFECTIVO", 3)))), 201);
        String id = v.path("id").asText();
        exigir(devolver(e.token(), id, lineaId(v), 1), 201);
        assertThat(stockTienda(clavo)).isEqualByComparingTo("10");
        exigir(post_(VENTAS + "/" + id + "/anulacion", e.token(), Map.of("motivo", "Error de caja")), 200);
        assertThat(stockTienda(clavo)).isEqualByComparingTo("12");
    }

    // ---------- Cambio margen-reportes-sin-costo ----------

    @Test
    void devolucionDeUnProductoSinCostoEnLosReportes() {
        String bolsa = producto("BOLSA", 0, 5, null, 20);
        JsonNode v = exigir(post_(VENTAS, e.token(), Map.of("lineas", List.of(linea(bolsa, 10)),
                "pagos", List.of(pago("EFECTIVO", 50)))), 201);
        exigir(devolver(e.token(), v.path("id").asText(), lineaId(v), 2), 201);

        Map<String, Object> fila = filas(baseDe(e.id()), "SELECT venta_neta, costo, margen, venta_sin_costo "
                + "FROM rpt_ventas_lineas WHERE tipo = 'DEVOLUCION'").get(0);
        assertThat(new BigDecimal(fila.get("venta_neta").toString())).isEqualByComparingTo("-10");
        assertThat(fila.get("costo")).isNull();
        assertThat(fila.get("margen")).isNull();
        assertThat(new BigDecimal(fila.get("venta_sin_costo").toString())).isEqualByComparingTo("-10");
    }
}
