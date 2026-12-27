package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Cambio limitar-espera-entre-operaciones, D3: la respuesta del proveedor se guarda aunque pase el límite. */
@TestPropertySource(properties = "app.bd.espera-bloqueo=2s")
class EsperaProveedorTest extends PruebaFacturacion {

    @Test
    void rechazoConLaVentaOcupada() throws Exception {
        String p = producto("TALADRO", 100, 500, null, 10);
        String venta = venderOk(clienteRuc("SIN RESPUESTA SAC"), "FACTURA", p, 1, 500);
        Object id = comprobanteDeVenta(venta).get("id");
        assertThat(comprobante(id).get("estado")).isEqualTo("PENDIENTE");
        sql(base(), "UPDATE comprobante SET cliente_nombre = 'RECHAZAR SAC' WHERE id = '" + id + "'");
        try (var c = DriverManager.getConnection(urlBase(base()), "postgres", ""); var st = c.createStatement()) {
            c.setAutoCommit(false);
            st.execute("LOCK TABLE venta_por_emitir IN SHARE MODE");
            var f = CompletableFuture.supplyAsync(
                    () -> post_(COMPROBANTES + "/" + id + "/reenvio", e.token(), null));
            Thread.sleep(4000);
            assertThat(f.isDone()).as("sigue esperando la venta").isFalse();
            c.commit();
            exigir(f.get(20, TimeUnit.SECONDS), 200);
        }
        Map<String, Object> c = comprobante(id);
        assertThat(c.get("estado")).isEqualTo("RECHAZADO");
        assertThat(c.get("intentos")).isEqualTo(2);
        assertThat(porEmitir(venta).get("motivo")).isEqualTo("RECHAZADO");
    }
}
