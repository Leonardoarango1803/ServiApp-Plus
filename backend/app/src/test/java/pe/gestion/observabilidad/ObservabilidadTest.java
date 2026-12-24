package pe.gestion.observabilidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.ApplicationEventPublisher;

import pe.gestion.plataforma.observabilidad.DisponibilidadAplicacion;

/** Puerto de gestión separado, solo sondas y métricas, y sondas de vida y disponibilidad (tarea 5.1). */
class ObservabilidadTest extends PruebaObservabilidad {

    @Test
    void lasSondasRespondenEnElPuertoDeGestion() {
        assertThat(puertoGestion).isNotEqualTo(puertoApi);
        assertThat(http(puertoGestion, "/actuator/health/liveness").statusCode()).isEqualTo(200);
        assertThat(http(puertoGestion, "/actuator/health/readiness").statusCode()).isEqualTo(200);
        assertThat(http(puertoGestion, "/actuator/health").statusCode()).isEqualTo(200);
    }

    @Test
    void elPuertoDeLaApiNoSirveRutasDeGestion() {
        for (String ruta : new String[] {"/actuator/prometheus", "/actuator/health", "/actuator/health/liveness",
                "/actuator/env", "/actuator"}) {
            assertThat(http(puertoApi, ruta).statusCode()).as(ruta).isEqualTo(404);
        }
    }

    @Test
    void soloSeExponenSondasYMetricas() {
        for (String ruta : new String[] {"/actuator/env", "/actuator/configprops", "/actuator/heapdump",
                "/actuator/threaddump", "/actuator/beans", "/actuator/loggers", "/actuator/metrics",
                "/actuator/mappings", "/actuator/shutdown", "/actuator"}) {
            assertThat(http(puertoGestion, ruta).statusCode()).as(ruta).isEqualTo(404);
        }
        // La salud no publica detalles (nombres de bases ni errores).
        assertThat(http(puertoGestion, "/actuator/health").body()).doesNotContain("components").doesNotContain("control");
    }

    @Test
    void lasMetricasSalenEnFormatoPrometheus() {
        // Una solicitud real a la API (sin token: 401) queda en las métricas HTTP.
        assertThat(http(puertoApi, "/api/v1/auth/sesiones/actual").statusCode()).isEqualTo(401);
        String metricas = metricas();
        assertThat(metricas).contains("# TYPE http_server_requests_seconds");
        assertThat(tieneSerie(metricas, "http_server_requests_seconds_count", Map.of("status", "401"))).isTrue();
        assertThat(tieneSerie(metricas, "hikaricp_connections", Map.of("pool", "control"))).isTrue();
        assertThat(metricas).contains("gestion_aprovisionamiento_pendientes").contains("gestion_respaldos_fallidos_total");
    }

    @Test
    void conLaBaseDeControlCaidaNoEstaListaPeroSigueViva() {
        doReturn(Health.down().build()).when(indicadorControl).health();
        assertThat(http(puertoGestion, "/actuator/health/readiness").statusCode()).isEqualTo(503);
        assertThat(http(puertoGestion, "/actuator/health/liveness").statusCode()).isEqualTo(200);
    }

    @Test
    void unaEmpresaConSuBaseCaidaNoSacaDeServicioALaInstancia() {
        EmpresaPrueba e = nuevaEmpresa();
        String base = romperBase(e.id());
        try {
            assertThat(fuentes.responde(e.id(), 2)).isFalse();
            assertThat(http(puertoGestion, "/actuator/health/readiness").statusCode()).isEqualTo(200);
            assertThat(http(puertoGestion, "/actuator/health/liveness").statusCode()).isEqualTo(200);
        } finally {
            repararBase(e.id(), base);
        }
    }

    @Test
    void laMigracionInicialRetieneElTraficoHastaTerminar() {
        DisponibilidadAplicacion[] d = new DisponibilidadAplicacion[1];
        ApplicationEventPublisher eventos = ev -> d[0].onApplicationEvent((AvailabilityChangeEvent<?>) ev);
        d[0] = new DisponibilidadAplicacion(eventos);

        d[0].retener();
        assertThat(d[0].getReadinessState()).isEqualTo(ReadinessState.REFUSING_TRAFFIC);
        // Spring Boot avisa que la aplicación está lista mientras la migración sigue: no se acepta tráfico aún.
        AvailabilityChangeEvent.publish(eventos, this, ReadinessState.ACCEPTING_TRAFFIC);
        assertThat(d[0].getReadinessState()).isEqualTo(ReadinessState.REFUSING_TRAFFIC);

        d[0].liberar();
        assertThat(d[0].getReadinessState()).isEqualTo(ReadinessState.ACCEPTING_TRAFFIC);
    }
}
