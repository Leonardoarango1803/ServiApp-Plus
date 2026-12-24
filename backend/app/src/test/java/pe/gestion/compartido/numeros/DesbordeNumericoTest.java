package pe.gestion.compartido.numeros;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import pe.gestion.compartido.error.ManejadorErrores;

/**
 * Cambio maximo-numeros-en-solicitudes: un número que no cabe en su columna (SQLState 22003) responde 400
 * {@code VALIDACION}; las demás violaciones de integridad siguen en 409 {@code CONFLICTO}.
 */
class DesbordeNumericoTest {

    private final ManejadorErrores manejador = new ManejadorErrores();

    private static DataIntegrityViolationException con(String estado) {
        return new DataIntegrityViolationException("x",
                new RuntimeException("envoltura", new SQLException("detalle", estado)));
    }

    @Test
    void desbordeResponde400() {
        ResponseEntity<ProblemDetail> r = manejador.integridad(con("22003"));
        assertThat(r.getStatusCode().value()).isEqualTo(400);
        assertThat(r.getBody().getProperties()).containsEntry("codigo", "VALIDACION");
        assertThat(r.getBody().getDetail()).doesNotContain("detalle");
    }

    @Test
    void duplicadoSigueEn409() {
        ResponseEntity<ProblemDetail> r = manejador.integridad(con("23505"));
        assertThat(r.getStatusCode().value()).isEqualTo(409);
        assertThat(r.getBody().getProperties()).containsEntry("codigo", "CONFLICTO");
    }
}
