package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 11.x: escenarios del spec tienda/ventas. */
class VentasTest extends PruebaIntegracion {

    EmpresaPrueba e;
    String tienda;
    String martillo;

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa("FERRETERIA");
        tienda = get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
        martillo = post_("/api/v1/productos", e.token(), Map.of("codigo", "MART-01", "nombre", "Martillo 16 oz",
                "unidad", "UND", "costo", 18, "precio", 25)).texto("id");
        post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tienda, "motivo", "INVENTARIO_INICIAL",
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", 10, "costoUnitario", 18))));
    }

    private void modo(String modo) {
        assertThat(put_("/api/v1/ventas/configuracion", e.token(), Map.of("modo", modo)).estado()).isEqualTo(200);
    }

    private Map<String, Object> pago(String medio, Object monto) {
        return Map.of("medioPago", medio, "monto", monto);
    }

    private Respuesta vender(String producto, Object cantidad, List<Map<String, Object>> pagos, Map<String, Object> extra) {
        Map<String, Object> s = new HashMap<>(Map.of("lineas", List.of(Map.of("productoId", producto, "cantidad", cantidad)),
                "pagos", pagos));
        if (extra != null) s.putAll(extra);
        return post_("/api/v1/ventas", e.token(), s);
    }

    private java.math.BigDecimal stockTienda(String producto) {
        java.math.BigDecimal total = java.math.BigDecimal.ZERO;
        for (JsonNode d : get_("/api/v1/inventario/productos/" + producto + "/stock", e.token()).cuerpo().path("detalle")) {
            if (d.path("almacenId").asText().equals(tienda)) total = total.add(d.path("cantidad").decimalValue());
        }
        return total;
    }

    @Test
    void modoSoloReporteDiarioRechazaVentaDetallada() {
        modo("REPORTE_DIARIO");
        Respuesta r = vender(martillo, 1, List.of(pago("EFECTIVO", 25)), null);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("MODO_VENTAS_NO_PERMITE");
        assertThat(r.cuerpo().path("detail").asText()).contains("REPORTE_DIARIO");
    }

    @Test
    void reporteDiarioCuadradoDescuadradoYDuplicado() {
        modo("AMBOS");
        Map<String, Object> reporte = Map.of("total", 1500, "pagos", List.of(pago("EFECTIVO", 800), pago("YAPE", 350),
                pago("TARJETA", 200), pago("A_CUENTA", 150)), "observaciones", "Día normal");
        Respuesta ok = post_("/api/v1/ventas/reportes-diarios", e.token(), reporte);
        assertThat(ok.estado()).isEqualTo(201);
        assertThat(ok.decimal("total")).isEqualByComparingTo("1500");

        Respuesta descuadrado = post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("total", 1500,
                "fecha", java.time.LocalDate.now().minusDays(1).toString(),
                "pagos", List.of(pago("EFECTIVO", 800), pago("YAPE", 650))));
        assertThat(descuadrado.estado()).isEqualTo(422);
        assertThat(descuadrado.codigo()).isEqualTo("REPORTE_DESCUADRADO");
        assertThat(descuadrado.decimal("diferencia")).isEqualByComparingTo("50");

        Respuesta duplicado = post_("/api/v1/ventas/reportes-diarios", e.token(), reporte);
        assertThat(duplicado.estado()).isEqualTo(409);
        assertThat(duplicado.codigo()).isEqualTo("REPORTE_DUPLICADO");

        Respuesta corregido = put_("/api/v1/ventas/reportes-diarios/" + ok.id(), e.token(),
                Map.of("total", 1600, "pagos", List.of(pago("EFECTIVO", 900), pago("YAPE", 350), pago("TARJETA", 200),
                        pago("A_CUENTA", 150))));
        assertThat(corregido.estado()).isEqualTo(200);
        assertThat(corregido.decimal("total")).isEqualByComparingTo("1600");
        assertThat(corregido.cuerpo().path("historial")).hasSize(1);
        assertThat(corregido.cuerpo().path("historial").get(0).path("datosAnteriores").path("total").decimalValue())
                .isEqualByComparingTo("1500");
    }

    @Test
    void ventaConPagoMixtoDescuentaStockYAsignaCorrelativo() {
        Respuesta v1 = vender(martillo, 2, List.of(pago("EFECTIVO", 30), pago("YAPE", 20)), null);
        assertThat(v1.estado()).isEqualTo(201);
        assertThat(v1.decimal("total")).isEqualByComparingTo("50.00");
        assertThat(stockTienda(martillo)).isEqualByComparingTo("8");
        Respuesta v2 = vender(martillo, 1, List.of(pago("EFECTIVO", 25)), null);
        assertThat(v2.cuerpo().path("numero").asLong()).isEqualTo(v1.cuerpo().path("numero").asLong() + 1);
    }

    @Test
    void elStockSaleDeUnAlmacenDeLaSedeDeLaVenta() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        String norte = post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Norte")).texto("id");
        String tiendaNorte = post_("/api/v1/almacenes", e.token(), Map.of("codigo", "T-NOR", "nombre", "Tienda Norte",
                "tipo", "TIENDA", "sedeId", norte)).texto("id");
        assertThat(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tiendaNorte,
                "motivo", "INVENTARIO_INICIAL", "lineas", List.of(Map.of("productoId", martillo, "cantidad", 5,
                        "costoUnitario", 18)))).estado()).isEqualTo(201);

        // Venta de la sede principal con el almacén de Norte: se rechaza y no mueve stock.
        Respuesta r = vender(martillo, 1, List.of(pago("EFECTIVO", 25)), Map.of("almacenId", tiendaNorte));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(400);
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("almacenId");
        assertThat(stockTienda(martillo)).isEqualByComparingTo("10");

        // La misma venta en la sede Norte sí sale de su almacén.
        Respuesta ok = vender(martillo, 1, List.of(pago("EFECTIVO", 25)), Map.of("sedeId", norte,
                "almacenId", tiendaNorte));
        assertThat(ok.estado()).as(ok.cuerpo().toString()).isEqualTo(201);
    }

    @Test
    void pagoIncompletoSeRechazaConSaldoPendiente() {
        Respuesta r = vender(martillo, 2, List.of(pago("EFECTIVO", 40)), null);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("PAGO_INCOMPLETO");
        assertThat(r.decimal("saldoPendiente")).isEqualByComparingTo("10");
        assertThat(stockTienda(martillo)).isEqualByComparingTo("10");
    }

    @Test
    void stockInsuficienteEnTiendaInformaDondeHay() {
        String alm = post_("/api/v1/almacenes", e.token(),
                Map.of("codigo", "ALM-01", "nombre", "Almacén 1", "tipo", "PRINCIPAL")).texto("id");
        String clavo = post_("/api/v1/productos", e.token(), Map.of("codigo", "CLAVO", "nombre", "Clavo",
                "unidad", "UND", "costo", 1, "precio", 2)).texto("id");
        post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", alm, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", clavo, "cantidad", 30, "costoUnitario", 1))));

        Respuesta r = vender(clavo, 1, List.of(pago("EFECTIVO", 2)), null);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("STOCK_INSUFICIENTE");
        assertThat(r.cuerpo().path("detail").asText()).contains("30 en ALM-01");
        assertThat(r.cuerpo().path("lugaresConStock").get(0).path("almacen").asText()).isEqualTo("ALM-01");
    }

    @Test
    void clienteNuevoDesdeLaVentaYVentaACuenta() {
        Respuesta sinCliente = vender(martillo, 2, List.of(pago("A_CUENTA", 50)), null);
        assertThat(sinCliente.estado()).isEqualTo(422);
        assertThat(sinCliente.codigo()).isEqualTo("CLIENTE_OBLIGATORIO");

        Respuesta conCliente = vender(martillo, 2, List.of(pago("EFECTIVO", 10), pago("A_CUENTA", 40)), Map.of("cliente",
                Map.of("tipoDocumento", "DNI", "numeroDocumento", "45678912", "nombre", "Ana Quispe")));
        assertThat(conCliente.estado()).isEqualTo(201);
        JsonNode encontrados = get_("/api/v1/clientes?q=45678912", e.token()).cuerpo();
        assertThat(encontrados).hasSize(1);
        assertThat(encontrados.get(0).path("saldo").decimalValue()).isEqualByComparingTo("40");

        // El cliente queda disponible para futuras ventas (no se duplica).
        Respuesta otra = vender(martillo, 1, List.of(pago("EFECTIVO", 25)), Map.of("clienteId",
                encontrados.get(0).path("id").asText()));
        assertThat(otra.estado()).isEqualTo(201);
        assertThat(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI", "numeroDocumento", "45678912",
                "nombre", "Duplicado")).estado()).isEqualTo(409);
    }

    @Test
    void anulacionDevuelveStockYNoReutilizaCorrelativo() {
        Respuesta v = vender(martillo, 2, List.of(pago("EFECTIVO", 50)), null);
        assertThat(stockTienda(martillo)).isEqualByComparingTo("8");
        Respuesta a = post_("/api/v1/ventas/" + v.id() + "/anulacion", e.token(), Map.of("motivo", "Cliente desistió"));
        assertThat(a.estado()).isEqualTo(200);
        assertThat(a.texto("estado")).isEqualTo("ANULADA");
        assertThat(stockTienda(martillo)).isEqualByComparingTo("10");
        assertThat(post_("/api/v1/ventas/" + v.id() + "/anulacion", e.token(), Map.of("motivo", "otra vez")).estado())
                .isEqualTo(409);
        Respuesta siguiente = vender(martillo, 1, List.of(pago("EFECTIVO", 25)), null);
        assertThat(siguiente.cuerpo().path("numero").asLong()).isEqualTo(v.cuerpo().path("numero").asLong() + 1);
    }

    @Test
    void resumenEnModoAmbosUsaElReporteDiarioYMuestraLaDiferencia() {
        modo("AMBOS");
        vender(martillo, 2, List.of(pago("EFECTIVO", 50)), null);
        post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("total", 60, "pagos", List.of(pago("EFECTIVO", 60))));
        JsonNode r = get_("/api/v1/ventas/resumen", e.token()).cuerpo();
        assertThat(r.path("total").decimalValue()).isEqualByComparingTo("60");
        JsonNode dia = r.path("dias").get(0);
        assertThat(r.path("dias")).hasSize(1);
        assertThat(dia.path("fuente").asText()).isEqualTo("REPORTE_DIARIO");
        assertThat(dia.path("totalDetallado").decimalValue()).isEqualByComparingTo("50");
        assertThat(dia.path("diferencia").decimalValue()).isEqualByComparingTo("10");
    }

    /** Cambio no-redondear-cantidades-del-inventario (issue #34): la venta no se guarda con otra cantidad. */
    @Test
    void ventaConCuatroDecimalesSeRechazaSinDejarVentaNiPago() {
        String base = baseDe(e.id());
        Object ventas = filas(base, "SELECT count(*) AS n FROM venta").get(0).get("n");
        Object pagos = filas(base, "SELECT count(*) AS n FROM venta_pago").get(0).get("n");
        Respuesta r = vender(martillo, new java.math.BigDecimal("1.2345"),
                List.of(pago("EFECTIVO", new java.math.BigDecimal("30.86"))), null);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("LINEAS_INVALIDAS");
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("cantidad");
        assertThat(filas(base, "SELECT count(*) AS n FROM venta").get(0).get("n")).isEqualTo(ventas);
        assertThat(filas(base, "SELECT count(*) AS n FROM venta_pago").get(0).get("n")).isEqualTo(pagos);
        assertThat(stockTienda(martillo)).isEqualByComparingTo("10");
    }
}
