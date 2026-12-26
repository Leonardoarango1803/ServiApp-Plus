package pe.gestion.reportes.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Cambio limitar-rangos-y-ejecuciones (issue #18), tarea 1.2: hasta 2 reportes a la vez por usuario y 4 por empresa;
 * el siguiente responde 429 DEMASIADAS_SOLICITUDES con los segundos para reintentar, y al terminar uno se libera.
 */
class EjecucionesReportesTest {

    private final LimitesReportes limites = new LimitesReportes(5000, 30000, 50000, 2, 4);
    private final EjecucionesReportes ejecuciones = new EjecucionesReportes(limites);
    private final UUID empresa = UUID.randomUUID();

    private static void demasiadas(Runnable r) {
        assertThatThrownBy(r::run).isInstanceOfSatisfying(ErrorNegocio.class, e -> {
            assertThat(e.estado().value()).isEqualTo(429);
            assertThat(e.codigo()).isEqualTo("DEMASIADAS_SOLICITUDES");
            assertThat(e.propiedades()).containsKey(ErrorNegocio.REINTENTAR_EN);
        });
    }

    @Test
    void tercerReporteDelMismoUsuarioResponde429HastaQueTermineOtro() {
        UUID ana = UUID.randomUUID();
        EjecucionesReportes.Permiso uno = ejecuciones.tomar(empresa, ana);
        EjecucionesReportes.Permiso dos = ejecuciones.tomar(empresa, ana);
        demasiadas(() -> ejecuciones.tomar(empresa, ana));

        // Otro usuario de la empresa sí puede.
        ejecuciones.tomar(empresa, UUID.randomUUID()).close();

        uno.close();
        ejecuciones.tomar(empresa, ana).close();
        dos.close();
        // Cerrar dos veces no libera un permiso de más.
        dos.close();
        EjecucionesReportes.Permiso a = ejecuciones.tomar(empresa, ana);
        EjecucionesReportes.Permiso b = ejecuciones.tomar(empresa, ana);
        demasiadas(() -> ejecuciones.tomar(empresa, ana));
        a.close();
        b.close();
    }

    @Test
    void quintoReporteDeLaEmpresaResponde429() {
        for (int i = 0; i < 4; i++) {
            ejecuciones.tomar(empresa, UUID.randomUUID());
        }
        demasiadas(() -> ejecuciones.tomar(empresa, UUID.randomUUID()));
        // Otra empresa no se ve afectada.
        ejecuciones.tomar(UUID.randomUUID(), UUID.randomUUID()).close();
    }
}
