package pe.gestion.plataforma.observabilidad;

import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Métricas de los procesos internos:
 * <ul>
 *   <li>{@value #PENDIENTES}: trabajos pendientes en la cola de aprovisionamiento; se consulta a lo más una vez por
 *   minuto y entre consultas se repite el último valor;</li>
 *   <li>{@value #RESPALDOS_FALLIDOS}: respaldos que fallaron desde el arranque.</li>
 * </ul>
 */
@Component
public class MetricasProcesos {

    private static final Logger log = LoggerFactory.getLogger(MetricasProcesos.class);
    public static final String PENDIENTES = "gestion.aprovisionamiento.pendientes";
    public static final String RESPALDOS_FALLIDOS = "gestion.respaldos.fallidos";
    static final long VIGENCIA_NANOS = TimeUnit.SECONDS.toNanos(60);

    private final JdbcTemplate jdbc;
    private final Counter respaldosFallidos;
    private double pendientes;
    private long consultadoEn;
    private boolean consultado;

    MetricasProcesos(MeterRegistry registro, JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.respaldosFallidos = Counter.builder(RESPALDOS_FALLIDOS)
                .description("Respaldos de empresa que fallaron").register(registro);
        Gauge.builder(PENDIENTES, this, MetricasProcesos::pendientes)
                .description("Trabajos pendientes en la cola de aprovisionamiento").register(registro);
    }

    /** Cuenta un respaldo fallido. */
    public void respaldoFallido() {
        respaldosFallidos.increment();
    }

    synchronized double pendientes() {
        long ahora = System.nanoTime();
        if (!consultado || ahora - consultadoEn >= VIGENCIA_NANOS) {
            consultadoEn = ahora;
            consultado = true;
            try {
                Long n = jdbc.queryForObject("SELECT count(*) FROM plataforma.trabajo_aprovisionamiento "
                        + "WHERE estado = 'PENDIENTE'", Long.class);
                pendientes = n == null ? 0 : n;
            } catch (RuntimeException e) {
                log.warn("No se pudo contar la cola de aprovisionamiento: {}", e.getMessage());
            }
        }
        return pendientes;
    }
}
