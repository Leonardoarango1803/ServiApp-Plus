package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio cuentas-y-prestamos, tareas 6.1 y 6.2: compras y abonos a proveedores pagados desde una cuenta. */
class ComprasDesdeCuentaTest extends PruebaFinanzas {

    private static final String CXP = "/api/v1/cuentas-por-pagar";

    private BigDecimal deuda(String proveedor) {
        return d(exigir(get_("/api/v1/proveedores/" + proveedor, e.token()), 200).path("deuda"));
    }

    private Map<String, Object> compra(String proveedor, Object monto, Object... pago) {
        return mapa("proveedorId", proveedor, "lineas", List.of(lineaCompra("Jean", 1, monto)),
                "pagos", pago.length == 0 ? List.of() : List.of(pagoCompra("CUENTA", monto, pago)));
    }

    @Test
    void compraPagadaPorTransferenciaYAnulada() {
        String bcp = banco("BCP Tienda", 1500, null);
        String rosita = proveedor("Confecciones Rosita");
        JsonNode c = comprarOk(compra(rosita, 1340, "cuentaId", bcp, "referencia", "OP-889201"));
        String id = c.path("id").asText();
        assertThat(c.path("pagos").get(0).path("cuentaId").asText()).isEqualTo(bcp);
        assertThat(c.path("pagos").get(0).path("referencia").asText()).isEqualTo("OP-889201");
        assertThat(saldo(bcp)).isEqualByComparingTo("160");
        JsonNode egreso = movimientosHoy(bcp).get(0);
        assertThat(egreso.path("tipo").asText()).isEqualTo("EGRESO");
        assertThat(egreso.path("naturaleza").asText()).isEqualTo("COMPRA_MERCADERIA");
        assertThat(egreso.path("proveedor").asText()).isEqualTo("Confecciones Rosita");
        assertThat(egreso.path("referenciaId").asText()).isEqualTo(id);

        // Cuenta sin saldo
        Respuesta sinSaldo = comprar(compra(rosita, 900, "cuentaId", bcp));
        assertThat(sinSaldo.codigo()).isEqualTo("SALDO_CUENTA_INSUFICIENTE");
        assertThat(sinSaldo.decimal("disponible")).isEqualByComparingTo("160");
        // Sin indicar la cuenta
        assertThat(comprar(compra(rosita, 10)).estado()).isEqualTo(201);
        assertThat(comprar(mapa("proveedorId", rosita, "lineas", List.of(lineaCompra("Jean", 1, 10)),
                "pagos", List.of(pagoCompra("CUENTA", 10)))).estado()).isEqualTo(400);

        // Anulación de la compra pagada desde la cuenta
        exigir(post_("/api/v1/compras/" + id + "/anulacion", e.token(), Map.of("motivo", "Mercadería devuelta")),
                200);
        assertThat(saldo(bcp)).isEqualByComparingTo("1500");
        JsonNode movs = movimientosHoy(bcp);
        assertThat(lista(movs).stream().anyMatch(m -> m.path("tipo").asText().equals("INGRESO")
                && m.path("referenciaId").asText().equals(id)
                && d(m.path("monto")).compareTo(new BigDecimal("1340")) == 0)).isTrue();

        // Sin el módulo de finanzas
        modulo("FINANZAS", false);
        assertThat(comprar(compra(rosita, 50, "cuentaId", bcp)).codigo()).isEqualTo("FINANZAS_NO_DISPONIBLE");
    }

    @Test
    void abonoDesdeElBancoAnuladoYCuentaInactiva() {
        String bcp = banco("BCP Tienda", 1200, null);
        String rosita = proveedor("Confecciones Rosita");
        comprarOk(compra(rosita, 1940));
        assertThat(deuda(rosita)).isEqualByComparingTo("1940");

        JsonNode abono = exigir(post_(CXP + "/abonos", e.token(), Map.of("proveedorId", rosita, "origen", "CUENTA",
                "cuentaId", bcp, "monto", 1000, "referencia", "OP-889305")), 201);
        assertThat(abono.path("cuentaId").asText()).isEqualTo(bcp);
        assertThat(deuda(rosita)).isEqualByComparingTo("940");
        assertThat(saldo(bcp)).isEqualByComparingTo("200");
        JsonNode egreso = movimientosHoy(bcp).get(0);
        assertThat(egreso.path("naturaleza").asText()).isEqualTo("COMPRA_MERCADERIA");
        assertThat(egreso.path("proveedor").asText()).isEqualTo("Confecciones Rosita");
        assertThat(egreso.path("referenciaId").asText()).isEqualTo(abono.path("id").asText());

        exigir(post_(CXP + "/abonos/" + abono.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Transferencia rechazada")), 200);
        assertThat(deuda(rosita)).isEqualByComparingTo("1940");
        assertThat(saldo(bcp)).isEqualByComparingTo("1200");

        // Cuenta inactiva
        String vieja = exigir(registrarCuenta("nombre", "Cuenta vieja", "tipo", "BANCO", "entidad", "BBVA"), 201)
                .path("id").asText();
        exigir(patch_(CUENTAS + "/" + vieja + "/estado", e.token(), Map.of("activo", false)), 200);
        Respuesta inactiva = post_(CXP + "/abonos", e.token(), Map.of("proveedorId", rosita, "origen", "CUENTA",
                "cuentaId", vieja, "monto", 10));
        assertThat(inactiva.estado()).isEqualTo(400);
        assertThat(inactiva.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("cuentaId");
        // El POS tampoco paga proveedores
        String pos = pos("POS Niubiz", 3.5, 2, bcp);
        assertThat(post_(CXP + "/abonos", e.token(), Map.of("proveedorId", rosita, "origen", "CUENTA",
                "cuentaId", pos, "monto", 10)).estado()).isEqualTo(400);
        assertThat(deuda(rosita)).isEqualByComparingTo("1940");
    }
}
