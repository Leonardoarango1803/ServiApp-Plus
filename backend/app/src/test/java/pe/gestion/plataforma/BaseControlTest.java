package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import pe.gestion.soporte.PruebaIntegracion;

/** Tarea 2.2: la base de control migra limpia y con sus semillas. */
class BaseControlTest extends PruebaIntegracion {

    @Autowired
    Flyway flywayControl;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void laBaseDeControlMigraSinPendientesYConSemillas() {
        assertThat(flywayControl.info().pending()).isEmpty();
        assertThat(flywayControl.info().applied()).hasSizeGreaterThanOrEqualTo(3);

        assertThat(jdbc.queryForList("SELECT codigo FROM plataforma.modulo", String.class))
                .contains("CONFIGURACION", "INVENTARIO", "ALMACENES", "VENTAS", "PERSONAL");
        assertThat(jdbc.queryForList("SELECT codigo FROM plataforma.plan", String.class))
                .contains("PRUEBA", "BASICO", "PRO");
        assertThat(jdbc.queryForObject("SELECT duracion_dias FROM plataforma.plan WHERE codigo = 'PRUEBA'", Integer.class))
                .isEqualTo(30);
        assertThat(jdbc.queryForObject("SELECT valor FROM plataforma.parametro_global WHERE codigo = 'TASA_IGV'", String.class))
                .isEqualTo("0.18");
        // usuario, membresia, token_renovacion, invitacion y enlace_contrasena
        assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema = 'auth'",
                Integer.class)).isEqualTo(5);
    }
}
