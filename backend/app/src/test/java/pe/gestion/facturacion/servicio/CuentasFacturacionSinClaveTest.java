package pe.gestion.facturacion.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.facturacion.servicio.CuentasFacturacionServicio.ConexionSolicitud;

/**
 * Cambio facturacion-electronica-sunat, tarea 3.3 (escenario de "Credenciales protegidas"): sin la clave de cifrado de
 * la plataforma, toda operación sobre la cuenta responde 503 {@code FACTURACION_NO_CONFIGURADA} antes de tocar la base
 * o el proveedor, y no hay cuenta con la que emitir.
 */
class CuentasFacturacionSinClaveTest {

    private final CuentasFacturacionServicio servicio = new CuentasFacturacionServicio(null, null,
            new CredencialesFacturacion("", new ObjectMapper()), null, null, null);

    private static void noConfigurada(ThrowingCallable llamada) {
        assertThatThrownBy(llamada).isInstanceOfSatisfying(ErrorNegocio.class, e -> {
            assertThat(e.estado().value()).isEqualTo(503);
            assertThat(e.codigo()).isEqualTo("FACTURACION_NO_CONFIGURADA");
        });
    }

    @Test
    void sinClaveRespondeNoConfigurada() {
        UUID id = UUID.randomUUID();
        noConfigurada(servicio::proveedores);
        noConfigurada(servicio::listar);
        noConfigurada(() -> servicio.obtener(id));
        noConfigurada(() -> servicio.conectar(new ConexionSolicitud("SIMULADO", "PRUEBA",
                Map.of("usuario", "demo", "clave", "pse_test_9f8e7d61"))));
        noConfigurada(() -> servicio.verificar(id));
        noConfigurada(() -> servicio.cambiarEstado(id, true));
        noConfigurada(() -> servicio.reemplazarCredenciales(id, Map.of("clave", "pse_test_1")));
        noConfigurada(() -> servicio.eliminar(id));
        assertThat(servicio.cuentaParaEmitir()).isEmpty();
        assertThat(servicio.cuenta(id)).isEmpty();
    }
}
