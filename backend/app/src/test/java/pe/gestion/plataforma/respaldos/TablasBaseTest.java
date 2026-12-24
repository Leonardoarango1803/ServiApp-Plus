package pe.gestion.plataforma.respaldos;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import com.zaxxer.hikari.HikariDataSource;

import pe.gestion.compartido.persistencia.AdministradorBasesDatos;
import pe.gestion.compartido.persistencia.FuentesDatosEmpresa;
import pe.gestion.compartido.respaldo.TablasBase;
import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.soporte.PruebaIntegracion;

/** Lectura y carga de tablas por COPY: una base sembrada se copia a otra vacía con los mismos datos. */
@SpringBootTest
@AutoConfigureMockMvc
class TablasBaseTest extends PruebaIntegracion {

    @Autowired AdministradorBasesDatos bd;
    @Autowired FuentesDatosEmpresa fuentes;

    @Test
    void laFotoNoVeLoQueSeEscribeMientrasSeLee() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String base = baseDe(e.id());
        try (Connection c = bd.conectar(base)) {
            TablasBase.abrirFoto(c);
            long categorias = TablasBase.contar(c, "categoria");
            long productos = TablasBase.contar(c, "producto");
            // Una "venta" en paralelo: cabecera y detalle en una transacción aparte.
            UUID categoria = UUID.randomUUID();
            sql(base, "BEGIN; INSERT INTO categoria (id, nombre) VALUES ('" + categoria + "', 'Paralela'); "
                    + "INSERT INTO producto (id, codigo, nombre, categoria_id, unidad) VALUES ('" + UUID.randomUUID()
                    + "', 'PAR-1', 'Paralelo', '" + categoria + "', 'UND'); COMMIT;");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            assertThat(TablasBase.exportar(c, "producto", List.of("id", "codigo"), out)).isEqualTo(productos);
            assertThat(TablasBase.contar(c, "categoria")).isEqualTo(categorias);
            assertThat(out.toString(java.nio.charset.StandardCharsets.UTF_8)).doesNotContain("PAR-1");
            c.rollback();
        }
        assertThat(filas(base, "SELECT count(*) AS n FROM producto WHERE codigo = 'PAR-1'").get(0).get("n")).isEqualTo(1L);
    }

    @Test
    void copiaUnaBaseSembradaAOtraVaciaConLosMismosDatos() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String origen = baseDe(e.id());
        UUID padre = UUID.randomUUID();
        UUID hija = UUID.randomUUID();
        sql(origen, "INSERT INTO categoria (id, nombre) VALUES ('" + padre + "', 'Ropa, \"premium\"\ny más: ñandú')");
        sql(origen, "INSERT INTO categoria (id, nombre, padre_id) VALUES ('" + hija + "', 'Hija', '" + padre + "')");
        // Al actualizar al padre su fila queda físicamente después de la hija: la auto-referencia se resuelve al
        // terminar el COPY, no fila por fila.
        sql(origen, "UPDATE categoria SET activo = activo WHERE id = '" + padre + "'");
        sql(origen, "INSERT INTO producto (id, codigo, nombre, descripcion, categoria_id, unidad, precio) VALUES ('"
                + UUID.randomUUID() + "', 'P-1', 'Café \"Altura\", 1 kg', E'línea 1\\nlínea 2\\r\\n', '" + hija
                + "', 'UND', 12.50)");

        String destino = "emp_copia_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        bd.crearSiNoExiste(destino);
        try {
            String version;
            Map<String, Long> filasOrigen = new LinkedHashMap<>();
            Map<String, byte[]> csv = new LinkedHashMap<>();
            List<TablasBase.Tabla> tablas;
            List<String> orden;
            List<TablasBase.Secuencia> secuencias;
            try (Connection c = bd.conectar(origen)) {
                TablasBase.abrirFoto(c);
                tablas = TablasBase.tablas(c);
                orden = TablasBase.ordenCarga(c, tablas.stream().map(TablasBase.Tabla::nombre).toList());
                version = PaqueteRespaldo.versionEsquema(c);
                secuencias = TablasBase.secuencias(c);
                for (String t : orden) {
                    List<String> cols = tablas.stream().filter(x -> x.nombre().equals(t)).findFirst().orElseThrow().columnas();
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    filasOrigen.put(t, TablasBase.exportar(c, t, cols, out));
                    csv.put(t, out.toByteArray());
                }
                c.rollback();
            }
            assertThat(tablas).extracting(TablasBase.Tabla::nombre).doesNotContain(TablasBase.HISTORIAL_MIGRACIONES);
            assertThat(orden.indexOf("categoria")).isLessThan(orden.indexOf("producto"));

            try (HikariDataSource ds = fuentes.crearPool(destino, 2, "prueba-copia")) {
                Flyway.configure().dataSource(ds).locations(MigradorEmpresas.UBICACION).target(version).load().migrate();
            }
            try (Connection c = bd.conectar(destino)) {
                c.setAutoCommit(false);
                TablasBase.vaciar(c, orden);
                for (String t : orden) {
                    List<String> cols = tablas.stream().filter(x -> x.nombre().equals(t)).findFirst().orElseThrow().columnas();
                    assertThat(TablasBase.importar(c, t, cols, new ByteArrayInputStream(csv.get(t))))
                            .as(t).isEqualTo(filasOrigen.get(t));
                }
                for (TablasBase.Secuencia s : secuencias) TablasBase.fijarSecuencia(c, s);
                c.commit();
                for (String t : orden) assertThat(TablasBase.contar(c, t)).as(t).isEqualTo(filasOrigen.get(t));
                assertThat(TablasBase.secuencias(c)).isEqualTo(secuencias);
            }

            String consulta = "SELECT nombre, descripcion, precio::text AS precio FROM producto ORDER BY codigo";
            assertThat(filas(destino, consulta)).isEqualTo(filas(origen, consulta));
            String categorias = "SELECT id::text, nombre, padre_id::text FROM categoria ORDER BY id";
            assertThat(filas(destino, categorias)).isEqualTo(filas(origen, categorias));
            assertThat(filas(destino, "SELECT nombre FROM categoria WHERE id = '" + padre + "'").get(0).get("nombre"))
                    .isEqualTo("Ropa, \"premium\"\ny más: ñandú");
        } finally {
            bd.eliminar(destino);
        }
    }
}
