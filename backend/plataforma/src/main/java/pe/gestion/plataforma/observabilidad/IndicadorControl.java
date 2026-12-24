package pe.gestion.plataforma.observabilidad;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Indicador de salud {@code control}: la base de control responde a {@code select 1}. Forma parte de la sonda de
 * disponibilidad; las bases de empresa no, para que una empresa caída no saque de servicio a la instancia. No publica
 * detalles: el motivo queda en el log.
 */
@Component("controlHealthIndicator")
public class IndicadorControl implements HealthIndicator {

    private static final Logger log = LoggerFactory.getLogger(IndicadorControl.class);
    private static final int ESPERA_SEGUNDOS = 3;

    private final DataSource control;

    IndicadorControl(DataSource control) {
        this.control = control;
    }

    @Override
    public Health health() {
        try (Connection c = control.getConnection(); Statement st = c.createStatement()) {
            st.setQueryTimeout(ESPERA_SEGUNDOS);
            st.execute("select 1");
            return Health.up().build();
        } catch (SQLException | RuntimeException e) {
            log.warn("La base de control no responde: {}", e.getMessage());
            return Health.down().build();
        }
    }
}
