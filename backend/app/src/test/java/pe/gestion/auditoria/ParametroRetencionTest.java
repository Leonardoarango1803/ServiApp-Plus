package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio auditoria-y-observabilidad, tarea 4.4: el parámetro global {@code AUDITORIA_RETENCION_MESES} solo acepta
 * valores entre su mínimo y su máximo, y las empresas no pueden cambiarlo.
 */
class ParametroRetencionTest extends PruebaIntegracion {

    private static final String CODIGO = "AUDITORIA_RETENCION_MESES";
    private static final String URL = "/api/v1/plataforma/parametros/" + CODIGO;

    private static String valor() {
        return String.valueOf(filas(CONTROL, "SELECT valor FROM plataforma.parametro_global WHERE codigo = '"
                + CODIGO + "'").get(0).get("valor"));
    }

    @Test
    void valorFueraDeRango() {
        String operador = tokenOperador();
        assertThat(valor()).isEqualTo("12");

        Respuesta uno = put_(URL, operador, Map.of("valor", "1"));
        assertThat(uno.estado()).isEqualTo(400);
        assertThat(uno.codigo()).isEqualTo("VALIDACION");
        assertThat(uno.cuerpo().toString()).contains("entre 3 y 60");
        assertThat(valor()).isEqualTo("12");

        assertThat(put_(URL, operador, Map.of("valor", "61")).estado()).isEqualTo(400);
        assertThat(put_(URL, operador, Map.of("valor", "2.5")).estado()).isEqualTo(400);
        assertThat(put_(URL, operador, Map.of("valor", "doce")).estado()).isEqualTo(400);
        // Cambio maximo-numeros-en-solicitudes: un entero que pasa el tope común sigue siendo 400 por rango.
        assertThat(put_(URL, operador, Map.of("valor", "20000000000")).estado()).isEqualTo(400);
        assertThat(valor()).isEqualTo("12");
        // Sin historial de los intentos rechazados.
        assertThat(filas(CONTROL, "SELECT 1 FROM plataforma.parametro_global_historial WHERE codigo = '" + CODIGO
                + "' AND valor_nuevo IN ('1', '61')")).isEmpty();

        // Los extremos del rango se aceptan.
        try {
            Respuesta tres = put_(URL, operador, Map.of("valor", "3"));
            assertThat(tres.estado()).as(tres.cuerpo().toString()).isEqualTo(200);
            assertThat(valor()).isEqualTo("3");
            assertThat(put_(URL, operador, Map.of("valor", "60")).estado()).isEqualTo(200);
        } finally {
            assertThat(put_(URL, operador, Map.of("valor", "12")).estado()).isEqualTo(200);
        }
        assertThat(valor()).isEqualTo("12");
    }

    @Test
    void lasEmpresasNoPuedenCambiarlo() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta r = put_("/api/v1/parametros/" + CODIGO, e.token(), Map.of("valor", "60"));
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("PARAMETRO_PROTEGIDO");
        assertThat(valor()).isEqualTo("12");
    }
}
