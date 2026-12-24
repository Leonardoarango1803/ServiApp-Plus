package pe.gestion.plataforma.observabilidad;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.zaxxer.hikari.metrics.MetricsTrackerFactory;
import com.zaxxer.hikari.metrics.micrometer.MicrometerMetricsTrackerFactory;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.config.MeterFilter;

/**
 * Métricas de la plataforma: tope de empresas en las métricas por empresa ({@code app.observabilidad.max-empresas})
 * y métricas de los pools de Hikari, que {@code FuentesDatosEmpresa} pasa a cada pool que crea.
 */
@Configuration(proxyBeanMethods = false)
class ConfiguracionObservabilidad {

    @Bean
    MeterFilter topeEmpresasMetricas(@Value("${app.observabilidad.max-empresas:500}") int maximo) {
        return MetricasEmpresa.tope(maximo);
    }

    @Bean
    MetricsTrackerFactory metricasPools(MeterRegistry registro) {
        return new MicrometerMetricsTrackerFactory(registro);
    }
}
