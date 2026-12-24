package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;

/** Tarea 1.1: la migración V1_13 da suscripción a las empresas que ya existían. */
class MigracionBackofficeTest extends PruebaBackoffice {

    private static final String PRUEBA = "00000000-0000-0000-0000-000000000001";
    private static final String BASICO = "00000000-0000-0000-0000-000000000002";

    private static String insertar(String id, String ruc, String estado, String plan, String venceEn, String activadaEn) {
        return "INSERT INTO plataforma.empresa (id, ruc, razon_social, tipo_contribuyente, rubro, correo_contacto, estado,"
                + " plan_id, nombre_bd, vence_en, activada_en) VALUES ('" + id + "', '" + ruc + "', 'Empresa " + ruc
                + "', 'RUC20', 'GENERAL', 'c@x.test', '" + estado + "', '" + plan + "', 'emp_" + ruc + "', "
                + venceEn + ", " + activadaEn + ")";
    }

    @Test
    void empresasExistentesRecibenSuscripcion() {
        String base = "migracion_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        sql("postgres", "CREATE DATABASE " + base);
        Flyway hasta12 = Flyway.configure().dataSource(urlBase(base), "postgres", "").locations("classpath:db/control")
                .target(MigrationVersion.fromVersion("1.12")).load();
        hasta12.migrate();

        LocalDate hoy = LocalDate.now(ZoneId.of("America/Lima"));
        String prueba = UUID.randomUUID().toString();
        String pagada = UUID.randomUUID().toString();
        String pendiente = UUID.randomUUID().toString();
        sql(base, insertar(prueba, "20000000001", "ACTIVA", PRUEBA, "DATE '" + hoy.plusDays(12) + "'",
                "now() - interval '18 days'"));
        sql(base, insertar(pagada, "20000000002", "ACTIVA", BASICO, "NULL", "now() - interval '90 days'"));
        sql(base, insertar(pendiente, "20000000003", "PENDIENTE", PRUEBA, "NULL", "NULL"));

        Flyway.configure().dataSource(urlBase(base), "postgres", "").locations("classpath:db/control").load().migrate();

        List<Map<String, Object>> s = filas(base, "SELECT s.empresa_id::text AS id, s.fin, p.codigo, s.ciclo, s.precio,"
                + " s.condiciones->'limites'->>'SEDES' AS sedes, ps.origen, e.vence_en"
                + " FROM plataforma.suscripcion s JOIN plataforma.plan p ON p.id = s.plan_id"
                + " JOIN plataforma.periodo_suscripcion ps ON ps.id = s.periodo_id"
                + " JOIN plataforma.empresa e ON e.id = s.empresa_id ORDER BY p.codigo");
        assertThat(s).hasSize(2);
        Map<String, Object> basico = s.get(0);
        assertThat(basico.get("id")).isEqualTo(pagada);
        assertThat(basico.get("origen")).isEqualTo("MIGRACION");
        assertThat(((Date) basico.get("fin")).toLocalDate()).isEqualTo(hoy.plusDays(30));
        assertThat(((Date) basico.get("vence_en")).toLocalDate()).isEqualTo(hoy.plusDays(30));
        assertThat(basico.get("ciclo")).isEqualTo("MENSUAL");
        assertThat(basico.get("sedes")).isEqualTo("2");
        Map<String, Object> enPrueba = s.get(1);
        assertThat(enPrueba.get("id")).isEqualTo(prueba);
        assertThat(enPrueba.get("origen")).isEqualTo("PRUEBA");
        assertThat(((Date) enPrueba.get("fin")).toLocalDate()).isEqualTo(hoy.plusDays(12));

        assertThat(filas(base, "SELECT empresa_id FROM plataforma.implementacion")).hasSize(2);
        assertThat(filas(base, "SELECT valor FROM plataforma.parametro_global WHERE codigo = 'DIAS_GRACIA'")
                .get(0).get("valor")).isEqualTo("7");
        sql("postgres", "DROP DATABASE " + base);
    }
}
