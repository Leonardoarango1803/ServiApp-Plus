package pe.gestion.plataforma.respaldos;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Toda columna de la base de una empresa cuyo nombre sugiere un secreto está clasificada: o la exportación la omite, o
 * figura aquí como revisada y no secreta. Una migración nueva con una columna así hace fallar esta prueba hasta
 * clasificarla.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ColumnasSecretasTest extends PruebaIntegracion {

    /** Nombres que sugieren un secreto. */
    private static final String SOSPECHOSA =
            "(clave|token|hash|secret|cifr|credencial|password|contrasena|api_key|(^|_)(firma|salt|iv|pin)(_|$))";

    /** Revisadas: no guardan secretos (tabla.columna). */
    private static final Set<String> NO_SECRETAS = Set.of("comprobante.hash");

    @Test
    void todaColumnaSospechosaEstaClasificada() {
        EmpresaPrueba e = nuevaEmpresa();
        List<Map<String, Object>> columnas = filas(baseDe(e.id()), "SELECT table_name, column_name FROM "
                + "information_schema.columns WHERE table_schema = 'public' AND column_name ~ '" + SOSPECHOSA + "' "
                + "AND table_name <> 'flyway_schema_history' ORDER BY 1, 2");
        assertThat(columnas).as("la base sembrada tiene columnas sospechosas que revisar").isNotEmpty();
        List<String> sinClasificar = new ArrayList<>();
        for (Map<String, Object> c : columnas) {
            String tabla = (String) c.get("table_name");
            String columna = (String) c.get("column_name");
            if (!ExportacionesServicio.secreta(tabla, columna) && !NO_SECRETAS.contains(tabla + "." + columna)) {
                sinClasificar.add(tabla + "." + columna);
            }
        }
        assertThat(sinClasificar).as("columnas sospechosas que la exportación incluiría").isEmpty();
    }

    @Test
    void columnasComunesNoSeOmiten() {
        for (String columna : new String[] {"nombre", "codigo", "clave_sunat_ok", "tokenizado", "mascara", "telefono"}) {
            if (columna.equals("clave_sunat_ok")) {
                assertThat(ExportacionesServicio.secreta("x", columna)).as(columna).isTrue();
            } else {
                assertThat(ExportacionesServicio.secreta("x", columna)).as(columna).isFalse();
            }
        }
        for (String columna : new String[] {"credenciales", "token", "token_verificacion", "token_chat_hash", "ip_hash",
                "codigo_hash", "contenido_hash", "clave", "secreto_webhook", "valor_cifrado"}) {
            assertThat(ExportacionesServicio.secreta("x", columna)).as(columna).isTrue();
        }
        assertThat(ExportacionesServicio.secreta("comprobante", "hash")).as("hash SUNAT, público").isFalse();
        assertThat(ExportacionesServicio.secreta("otra_tabla", "hash")).as("hash de otra tabla").isTrue();
    }
}
