package pe.gestion.facturacion.proveedores;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Cambio limitar-rangos-y-ejecuciones (issue #18), tarea 1.2: el proveedor simulado guarda hasta 10 000 tickets y, al
 * pasar ese número, descarta los más antiguos.
 */
class ProveedorSimuladoTicketsTest {

    private static final Map<String, String> CREDENCIALES = Map.of("usuario", "demo", "clave", "pse_test_1");

    @Test
    void elTicket10001DescartaElMasAntiguo() {
        ProveedorSimulado proveedor = new ProveedorSimulado();
        String primero = null;
        String ultimo = null;
        for (int i = 0; i <= ProveedorSimulado.MAX_TICKETS; i++) {
            String ticket = proveedor.enviarBaja(CREDENCIALES, "PRUEBAS", "RA-" + i, null, null, "Error").ticket();
            if (primero == null) primero = ticket;
            ultimo = ticket;
        }
        assertThat(ProveedorSimulado.MAX_TICKETS).isEqualTo(10_000);
        assertThat(proveedor.consultarTicket(CREDENCIALES, "PRUEBAS", primero).codigo())
                .isEqualTo(ProveedorSimulado.CODIGO_TICKET_INEXISTENTE);
        assertThat(proveedor.consultarTicket(CREDENCIALES, "PRUEBAS", ultimo).estado())
                .isEqualTo(ProveedorFacturacion.EN_PROCESO);
    }
}
