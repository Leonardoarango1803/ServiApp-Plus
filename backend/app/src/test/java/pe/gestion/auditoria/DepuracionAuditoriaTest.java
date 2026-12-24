package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import pe.gestion.plataforma.auditoria.DepuracionAuditoria;
import pe.gestion.soporte.PruebaIntegracion;

/** Cambio auditoria-y-observabilidad, tarea 4.5: depuración diaria de la auditoría por antigüedad. */
class DepuracionAuditoriaTest extends PruebaIntegracion {

    @Autowired
    DepuracionAuditoria depuracion;

    /** Inserta {@code cantidad} registros con la antigüedad indicada en la base de la empresa. */
    private static void registros(UUID empresa, String antiguedad, String accion, int cantidad) {
        sql(baseDe(empresa), "INSERT INTO auditoria (id, fecha, actor, tipo, accion) SELECT gen_random_uuid(), "
                + "now() - interval '" + antiguedad + "', 'SISTEMA', 'ACCION', '" + accion + "' "
                + "FROM generate_series(1, " + cantidad + ")");
    }

    private static long contar(UUID empresa, String accion) {
        return ((Number) filas(baseDe(empresa), "SELECT count(*) AS n FROM auditoria WHERE accion = '" + accion + "'")
                .get(0).get("n")).longValue();
    }

    @Test
    void depuracionDiariaBorraLoDeMasDeDoceMesesEnCadaEmpresa() {
        assertThat(depuracion.mesesRetencion()).isEqualTo(12);
        EmpresaPrueba a = nuevaEmpresa();
        EmpresaPrueba b = nuevaEmpresa();
        EmpresaPrueba rota = nuevaEmpresa();
        // Más de un lote en la empresa A.
        registros(a.id(), "13 months", "PRUEBA.VIEJO", 5_003);
        registros(a.id(), "11 months", "PRUEBA.NUEVO", 2);
        registros(b.id(), "13 months", "PRUEBA.VIEJO", 1);
        registros(b.id(), "12 months 1 day", "PRUEBA.VIEJO", 1);
        registros(b.id(), "11 months", "PRUEBA.NUEVO", 1);
        registros(rota.id(), "13 months", "PRUEBA.VIEJO", 1);

        // Una empresa cuya depuración falla no detiene a las demás.
        sql(baseDe(rota.id()), "ALTER TABLE auditoria RENAME TO auditoria_movida");
        DepuracionAuditoria.Resultado r;
        try {
            r = depuracion.depurar();
        } finally {
            sql(baseDe(rota.id()), "ALTER TABLE auditoria_movida RENAME TO auditoria");
        }

        assertThat(r.meses()).isEqualTo(12);
        assertThat(r.fallidas()).contains(rota.id()).doesNotContain(a.id(), b.id());
        assertThat(r.borrados()).isGreaterThanOrEqualTo(5_005);
        assertThat(contar(a.id(), "PRUEBA.VIEJO")).isZero();
        assertThat(contar(a.id(), "PRUEBA.NUEVO")).isEqualTo(2);
        assertThat(contar(b.id(), "PRUEBA.VIEJO")).isZero();
        assertThat(contar(b.id(), "PRUEBA.NUEVO")).isEqualTo(1);
        // Los registros recientes de la empresa (su inicio de sesión) se conservan.
        assertThat(contar(a.id(), "SESION.INICIADA")).isPositive();
        assertThat(contar(rota.id(), "PRUEBA.VIEJO")).isEqualTo(1);

        // Fuera de la depuración la base sigue rechazando el borrado.
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sql(baseDe(a.id()), "DELETE FROM auditoria"))
                .hasMessageContaining("solo lectura");
    }

    @Test
    void laRetencionSigueAlParametroGlobal() {
        EmpresaPrueba a = nuevaEmpresa();
        registros(a.id(), "5 months", "PRUEBA.CINCO", 1);
        registros(a.id(), "3 months", "PRUEBA.TRES", 1);
        sql(CONTROL, "UPDATE plataforma.parametro_global SET valor = '4' WHERE codigo = 'AUDITORIA_RETENCION_MESES'");
        try {
            assertThat(depuracion.mesesRetencion()).isEqualTo(4);
            depuracion.depurar();
        } finally {
            sql(CONTROL, "UPDATE plataforma.parametro_global SET valor = '12' "
                    + "WHERE codigo = 'AUDITORIA_RETENCION_MESES'");
        }
        assertThat(contar(a.id(), "PRUEBA.CINCO")).isZero();
        assertThat(contar(a.id(), "PRUEBA.TRES")).isEqualTo(1);
    }
}
