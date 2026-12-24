package pe.gestion.observabilidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import pe.gestion.plataforma.observabilidad.MetricasEmpresa;
import pe.gestion.plataforma.respaldos.RespaldosServicio;

/** Métricas por empresa, tope de empresas, pools y procesos internos (tareas 5.2 y 5.3). */
class MetricasEmpresaTest extends PruebaObservabilidad {

    @Autowired RespaldosServicio respaldos;

    @Test
    void losErroresDeUnaEmpresaSeCuentanPorResultado() {
        EmpresaPrueba a = nuevaEmpresa();
        for (int i = 0; i < 8; i++) {
            assertThat(mvc(get(RUTA_OK), a.token()).getResponse().getStatus()).isEqualTo(200);
        }
        for (int i = 0; i < 2; i++) {
            assertThat(fallo(a.token()).getResponse().getStatus()).isEqualTo(500);
        }

        String metricas = metricas();
        String id = a.id().toString();
        assertThat(valor(metricas, "gestion_empresa_solicitudes_total", Map.of("empresa", id, "resultado", "ok")))
                .isEqualTo(8.0);
        assertThat(valor(metricas, "gestion_empresa_solicitudes_total",
                Map.of("empresa", id, "resultado", "servidor"))).isEqualTo(2.0);
        assertThat(tieneSerie(metricas, "gestion_empresa_solicitudes_total",
                Map.of("empresa", id, "resultado", "cliente"))).isFalse();
        assertThat(valor(metricas, "gestion_empresa_latencia_seconds_count", Map.of("empresa", id))).isEqualTo(10.0);
        // Ni nombre ni RUC: la empresa va solo por su id.
        assertThat(metricas).doesNotContain(a.ruc());
        // El pool de la empresa publica sus conexiones con su nombre.
        assertThat(tieneSerie(metricas, "hikaricp_connections", Map.of("pool", "empresa-" + id))).isTrue();
        assertThat(tieneSerie(metricas, "hikaricp_connections_active", Map.of("pool", "empresa-" + id))).isTrue();
        assertThat(tieneSerie(metricas, "hikaricp_connections_idle", Map.of("pool", "empresa-" + id))).isTrue();
    }

    @Test
    void lasRutasPublicasYLasLecturasTambienCuentan() {
        EmpresaPrueba a = nuevaEmpresa();
        // Lectura de la empresa con un error del cliente (404 de una ruta inexistente).
        assertThat(mvc(get("/api/v1/no-existe"), a.token()).getResponse().getStatus()).isEqualTo(404);
        String metricas = metricas();
        assertThat(valor(metricas, "gestion_empresa_solicitudes_total",
                Map.of("empresa", a.id().toString(), "resultado", "cliente"))).isEqualTo(1.0);
    }

    @Test
    void alCerrarElPoolDeUnaEmpresaSaleDeLasMetricas() {
        EmpresaPrueba a = nuevaEmpresa();
        mvc(get(RUTA_OK), a.token());
        assertThat(tieneSerie(metricas(), "hikaricp_connections", Map.of("pool", "empresa-" + a.id()))).isTrue();
        fuentes.cerrar(a.id());
        assertThat(tieneSerie(metricas(), "hikaricp_connections", Map.of("pool", "empresa-" + a.id()))).isFalse();
    }

    @Test
    void conElTopeAlcanzadoLaEmpresaNuevaNoAgregaSeries() {
        SimpleMeterRegistry registro = new SimpleMeterRegistry();
        registro.config().meterFilter(MetricasEmpresa.tope(500));
        MetricasEmpresa metricas = new MetricasEmpresa(registro);
        for (int i = 0; i < 500; i++) {
            metricas.registrar(UUID.randomUUID(), 200, Duration.ofMillis(5), "GET /x", "id");
        }
        UUID numero501 = UUID.randomUUID();
        metricas.registrar(numero501, 500, Duration.ofMillis(5), "GET /x", "id-501");
        metricas.registrar(numero501, 200, Duration.ofMillis(5), "GET /x", "id-501b");

        Set<String> empresas = registro.find(MetricasEmpresa.SOLICITUDES).counters().stream()
                .map(c -> c.getId().getTag("empresa")).collect(Collectors.toSet());
        assertThat(empresas).hasSize(500).doesNotContain(numero501.toString());
        assertThat(registro.find(MetricasEmpresa.LATENCIA).timers()).hasSize(500);
        // Las demás métricas siguen funcionando.
        Counter otra = registro.counter("gestion.otra", "tipo", "x");
        otra.increment();
        assertThat(registro.find("gestion.otra").counter().count()).isEqualTo(1.0);
        // En memoria (estado técnico) la empresa sí se cuenta.
        assertThat(metricas.de(numero501)).hasValueSatisfying(c -> {
            assertThat(c.solicitudes()).isEqualTo(2);
            assertThat(c.servidor()).isEqualTo(1);
            assertThat(c.ultimoError().idSolicitud()).isEqualTo("id-501");
        });
    }

    @Test
    void unRespaldoFallidoAumentaLaMetrica() {
        EmpresaPrueba e = nuevaEmpresa();
        respaldos.ejecutarPendientes();
        double antes = valor(metricas(), "gestion_respaldos_fallidos_total", Map.of());
        String base = romperBase(e.id());
        try {
            Respuesta r = post_("/api/v1/plataforma/empresas/" + e.id() + "/respaldos", tokenOperador(),
                    Map.of("motivo", "Prueba de métricas"));
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
            respaldos.ejecutarPendientes();
        } finally {
            repararBase(e.id(), base);
        }
        assertThat(valor(metricas(), "gestion_respaldos_fallidos_total", Map.of())).isEqualTo(antes + 1);
    }
}
