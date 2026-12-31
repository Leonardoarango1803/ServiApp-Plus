package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.precios.PruebaPrecios;

/**
 * Cambio indices-de-consultas-diarias: las consultas de todos los días se resuelven con un índice.
 * <p>
 * Mira el plan y no el tiempo, que depende de lo cargado que esté el equipo. Con {@code enable_seqscan = off}
 * PostgreSQL evita recorrer la tabla si hay un índice que sirva. Las consultas son copias de las reales: si una cambia,
 * hay que cambiarla también aquí.
 */
class IndicesConsultasTest extends PruebaPrecios {

    private static final String ALGUNO = "'" + UUID.randomUUID() + "'";

    /** Índice esperado → consulta que lo necesita, en la base de una empresa. */
    private static final Map<String, String> DE_EMPRESA = Map.of(
            "ix_venta_linea_venta", "SELECT * FROM venta_linea WHERE venta_id = " + ALGUNO,
            "ix_venta_pago_venta", "SELECT * FROM venta_pago WHERE venta_id = " + ALGUNO,
            "ix_venta_devolucion_linea_devolucion",
            "SELECT * FROM venta_devolucion_linea WHERE devolucion_id = " + ALGUNO,
            "ix_venta_cliente",
            "SELECT * FROM venta WHERE cliente_id = " + ALGUNO + " ORDER BY fecha_hora DESC LIMIT 5",
            "ix_kardex_movimiento", "SELECT * FROM kardex WHERE movimiento_id = " + ALGUNO,
            "ix_producto_codigo_barras_producto",
            "SELECT * FROM producto_codigo_barras WHERE producto_id = " + ALGUNO,
            "ix_compra_recepcion", "SELECT * FROM compra WHERE recepcion_id = " + ALGUNO);

    @Autowired
    MigradorEmpresas migrador;

    @Test
    void laEmpresaNuevaResuelveSusConsultasDiariasConIndice() {
        comprobarPlanes(baseDe(e.id()));
    }

    @Test
    void cerrarLasSesionesDeUnaPersonaUsaSuIndice() {
        assertThat(plan(CONTROL, "UPDATE auth.token_renovacion SET revocado = true WHERE usuario_id = " + ALGUNO
                + " AND revocado = false")).contains("ix_token_usuario_vigente");
    }

    @Test
    void laEmpresaExistenteRecibeLosIndicesSinCambiarSusDatos() {
        String polo = producto("POLO", 20, 10);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 2)), null, 40)), 201);
        String base = baseDe(e.id());
        String conteo = "SELECT (SELECT count(*) FROM venta) AS ventas, (SELECT count(*) FROM venta_linea) AS lineas,"
                + " (SELECT count(*) FROM venta_pago) AS pagos, (SELECT count(*) FROM kardex) AS kardex,"
                + " (SELECT sum(total) FROM venta) AS total";
        var antes = filas(base, conteo);
        assertThat(antes.get(0).get("ventas")).isEqualTo(1L);

        DE_EMPRESA.keySet().forEach(indice -> sql(base, "DROP INDEX " + indice));
        // Las posteriores a los índices también se deshacen: las migraciones se aplican en orden
        sql(base, "DROP TABLE caja_conteo; ALTER TABLE producto DROP COLUMN sin_precio;"
                + " ALTER TABLE modelo DROP COLUMN sin_precio");
        sql(base, "DELETE FROM flyway_schema_history WHERE version IN ('1.67', '1.68', '1.69', '1.70',"
                + " '1.71', '1.72', '1.73', '1.74', '1.75')");
        migrador.migrar(e.id(), base);

        comprobarPlanes(base);
        assertThat(filas(base, conteo)).isEqualTo(antes);
    }

    private static void comprobarPlanes(String base) {
        DE_EMPRESA.forEach((indice, consulta) -> assertThat(plan(base, consulta)).as(consulta).contains(indice));
    }

    private static String plan(String base, String consulta) {
        try (Connection c = DriverManager.getConnection(urlBase(base), "postgres", "");
             Statement st = c.createStatement()) {
            st.execute("SET enable_seqscan = off");
            StringBuilder plan = new StringBuilder();
            try (ResultSet rs = st.executeQuery("EXPLAIN " + consulta)) {
                while (rs.next()) plan.append(rs.getString(1)).append('\n');
            }
            return plan.toString();
        } catch (SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
