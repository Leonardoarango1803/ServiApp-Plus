package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 3.1, 3.2 y 3.3: una base por empresa, migración aislada y aislamiento de datos. */
class AislamientoEmpresasTest extends PruebaIntegracion {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MigradorEmpresas migrador;

    @Test
    void cadaEmpresaUsaSuPropiaBaseDeDatos() {
        EmpresaPrueba a = nuevaEmpresa();
        EmpresaPrueba b = nuevaEmpresa();

        List<String> bases = jdbc.queryForList("SELECT datname FROM pg_database", String.class);
        assertThat(bases).contains(baseDe(a.id()), baseDe(b.id()));

        post_("/api/v1/sedes", a.token(), Map.of("codigo", "SOLO-A", "nombre", "Sede de A"));
        assertThat(get_("/api/v1/sedes", a.token()).cuerpo().findValuesAsText("codigo")).contains("SOLO-A");
        assertThat(get_("/api/v1/sedes", b.token()).cuerpo().findValuesAsText("codigo")).doesNotContain("SOLO-A");
    }

    @Test
    void intentoDeAccesoCruzadoRespondeNoEncontrado() {
        EmpresaPrueba a = nuevaEmpresa();
        EmpresaPrueba b = nuevaEmpresa();
        Respuesta creado = post_("/api/v1/productos", b.token(),
                Map.of("codigo", "SECRETO-B", "nombre", "Producto de B", "unidad", "UND", "costo", 1, "precio", 2));
        assertThat(creado.estado()).isEqualTo(201);
        UUID productoDeB = creado.id();

        Respuesta r = get_("/api/v1/productos/" + productoDeB, a.token());
        assertThat(r.estado()).isEqualTo(404);
        assertThat(r.cuerpo().toString()).doesNotContain("SECRETO-B");
    }

    @Test
    void siLaMigracionDeUnaEmpresaFallaLasDemasMigranYEllaQuedaFueraDeServicio() {
        EmpresaPrueba sana = nuevaEmpresa();
        EmpresaPrueba rota = nuevaEmpresa();
        // Se altera el historial de Flyway de una empresa: la validación del checksum fallará.
        sql(baseDe(rota.id()), "UPDATE flyway_schema_history SET checksum = checksum + 1 WHERE version = '1.3'");

        List<MigradorEmpresas.Resultado> resultados = migrador.migrarTodas();

        assertThat(resultados).anyMatch(x -> x.empresaId().equals(sana.id()) && x.exito());
        assertThat(resultados).anyMatch(x -> x.empresaId().equals(rota.id()) && !x.exito());
        assertThat(get_("/api/v1/sedes", sana.token()).estado()).isEqualTo(200);
        Respuesta r = get_("/api/v1/sedes", rota.token());
        assertThat(r.estado()).isEqualTo(503);
        assertThat(r.codigo()).isEqualTo("EMPRESA_EN_MANTENIMIENTO");

        // Al reparar la base y volver a migrar, la empresa vuelve a estar disponible.
        sql(baseDe(rota.id()), "UPDATE flyway_schema_history SET checksum = checksum - 1 WHERE version = '1.3'");
        migrador.migrarTodas();
        assertThat(get_("/api/v1/sedes", rota.token()).estado()).isEqualTo(200);
    }
}
