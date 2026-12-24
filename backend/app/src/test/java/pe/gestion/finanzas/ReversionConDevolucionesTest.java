package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio revertir-finanzas-tras-devolucion (issue #2): al anular una venta que tuvo devoluciones reembolsadas en
 * efectivo, Finanzas revierte por medio solo lo que queda, con el mismo reparto que la caja.
 */
class ReversionConDevolucionesTest extends PruebaFinanzas {

    private static final String VENTAS = "/api/v1/ventas";

    private String producto;
    private String caja;
    private String sesion;

    private void preparar() {
        producto = producto("POLO", 1, 10000);
        caja = caja("CAJA-1");
        sesion = abrirOk(e.token(), caja, 100);
    }

    private JsonNode vender(List<Map<String, Object>> pagos, int total) {
        Respuesta r = vender(e.token(), producto, total, pagos, caja);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.cuerpo();
    }

    private void devolver(JsonNode venta, int cantidad) {
        String linea = venta.path("lineas").get(0).path("id").asText();
        Respuesta r = post_(VENTAS + "/" + venta.path("id").asText() + "/devoluciones", e.token(), Map.of(
                "motivo", "Talla equivocada", "cajaId", caja,
                "lineas", List.of(Map.of("lineaId", linea, "cantidad", cantidad))));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(r.decimal("efectivo")).isEqualByComparingTo(String.valueOf(cantidad));
    }

    private void anular(JsonNode venta) {
        exigir(post_(VENTAS + "/" + venta.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Error de cobro", "cajaId", caja)), 200);
    }

    /** Reversiones de la venta registradas hoy en la cuenta. */
    private List<JsonNode> reversiones(String cuenta) {
        List<JsonNode> r = new ArrayList<>();
        movimientosHoy(cuenta).forEach(m -> {
            if ("ANULACION_VENTA".equals(m.path("origen").asText())) r.add(m);
        });
        return r;
    }

    /** Egresos en efectivo de la sesión con el origen indicado. */
    private List<JsonNode> efectivoDeCaja(String origen) {
        List<JsonNode> r = new ArrayList<>();
        sesion(e.token(), sesion).path("movimientos").forEach(m -> {
            if (origen.equals(m.path("origen").asText()) && m.path("efectivo").asBoolean()) r.add(m);
        });
        return r;
    }

    @Test
    void yapeConDevolucionEnEfectivo() {
        String bcp = banco("BCP Tienda", 0, null);
        asociar("YAPE", null, bcp);
        preparar();
        JsonNode venta = vender(List.of(pago("YAPE", 100)), 100);
        devolver(venta, 30);
        anular(venta);

        List<JsonNode> rev = reversiones(bcp);
        assertThat(rev).hasSize(1);
        assertThat(rev.get(0).path("tipo").asText()).isEqualTo("EGRESO");
        assertThat(d(rev.get(0).path("monto"))).isEqualByComparingTo("70");
        assertThat(rev.get(0).path("referenciaId").asText()).isEqualTo(venta.path("id").asText());
        assertThat(saldo(bcp)).isEqualByComparingTo("30");
        List<JsonNode> devolucion = efectivoDeCaja("DEVOLUCION_VENTA");
        assertThat(devolucion).hasSize(1);
        assertThat(d(devolucion.get(0).path("monto"))).isEqualByComparingTo("30");
        assertThat(efectivoDeCaja("ANULACION_VENTA")).isEmpty();
    }

    @Test
    void pagoMixtoDescuentaPrimeroDelEfectivo() {
        String bcp = banco("BCP Tienda", 0, null);
        asociar("YAPE", null, bcp);
        preparar();
        JsonNode venta = vender(List.of(pago("EFECTIVO", 50), pago("YAPE", 50)), 100);
        devolver(venta, 30);
        anular(venta);

        List<JsonNode> rev = reversiones(bcp);
        assertThat(rev).hasSize(1);
        assertThat(d(rev.get(0).path("monto"))).isEqualByComparingTo("50");
        assertThat(saldo(bcp)).isEqualByComparingTo("0");
        List<JsonNode> anulacion = efectivoDeCaja("ANULACION_VENTA");
        assertThat(anulacion).hasSize(1);
        assertThat(d(anulacion.get(0).path("monto"))).isEqualByComparingTo("20");
        // Fondo 100 + 50 en efectivo − 30 devueltos − 20 de la anulación
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("100");
    }

    @Test
    void medioSinRestoNoMueveSuCuenta() {
        String bcp = banco("BCP Tienda", 0, null);
        String bbva = banco("BBVA Tienda", 0, null);
        asociar("YAPE", null, bcp);
        medio("TRANSFERENCIA", "Transferencia");
        asociar("TRANSFERENCIA", null, bbva);
        preparar();
        JsonNode venta = vender(List.of(pago("YAPE", 50), pago("TRANSFERENCIA", 50)), 100);
        devolver(venta, 60);
        anular(venta);

        assertThat(reversiones(bcp)).isEmpty();
        assertThat(saldo(bcp)).isEqualByComparingTo("50");
        List<JsonNode> rev = reversiones(bbva);
        assertThat(rev).hasSize(1);
        assertThat(d(rev.get(0).path("monto"))).isEqualByComparingTo("40");
        assertThat(saldo(bbva)).isEqualByComparingTo("10");
    }

    @Test
    void tarjetaConDevolucionEnEfectivo() {
        String bcp = banco("BCP Tienda", 0, null);
        String pos = pos("POS Niubiz", 3.5, 2, bcp);
        asociar("TARJETA", null, pos);
        preparar();
        vender(List.of(pago("TARJETA", 160)), 160);
        JsonNode venta = vender(List.of(pago("TARJETA", 40)), 40);
        devolver(venta, 10);
        anular(venta);

        JsonNode grupo = liquidaciones(pos).get(0);
        assertThat(grupo.path("fechaVenta").asText()).isEqualTo(pe.gestion.compartido.tiempo.Fechas.hoy().toString());
        assertThat(d(grupo.path("bruto"))).isEqualByComparingTo("170");
        assertThat(d(cuenta(pos).path("porLiquidar"))).isEqualByComparingTo("170");
    }

    @Test
    void ventaSinDevolucionesReviertePorCompleto() {
        String bcp = banco("BCP Tienda", 0, null);
        asociar("YAPE", null, bcp);
        preparar();
        JsonNode venta = vender(List.of(pago("YAPE", 50)), 50);
        anular(venta);

        List<JsonNode> rev = reversiones(bcp);
        assertThat(rev).hasSize(1);
        assertThat(d(rev.get(0).path("monto"))).isEqualByComparingTo("50");
        assertThat(saldo(bcp)).isEqualByComparingTo("0");
    }
}
