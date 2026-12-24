package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio corregir-hallazgos-altos-seguridad, grupo 4: el acceso de soporte termina al revocar al operador. */
class SoporteOperadorRevocadoTest extends PruebaBackoffice {

    private String abrir(OperadorPrueba op, EmpresaPrueba e) {
        Respuesta a = post_("/api/v1/plataforma/empresas/" + e.id() + "/soporte", op.token(),
                Map.of("motivo", "Revisar caja", "minutos", 240, "modo", "LECTURA"));
        assertThat(a.estado()).as(a.cuerpo().toString()).isEqualTo(201);
        return a.texto("token");
    }

    private JsonNode accesoEnEmpresa(EmpresaPrueba e) {
        return get_("/api/v1/soporte/accesos", e.token()).cuerpo().get(0);
    }

    @Test
    void operadorDesactivadoPierdeSusAccesos() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        String token = abrir(op, e);
        assertThat(get_("/api/v1/almacenes", token).estado()).isEqualTo(200);

        Respuesta baja = patch_("/api/v1/plataforma/operadores/" + op.id() + "/estado", tokenOperador(),
                Map.of("activo", false));
        assertThat(baja.estado()).as(baja.cuerpo().toString()).isEqualTo(200);

        Respuesta r = get_("/api/v1/almacenes", token);
        assertThat(r.estado()).isEqualTo(401);
        assertThat(r.codigo()).isEqualTo("ACCESO_SOPORTE_TERMINADO");

        // La empresa ve el cierre, con la fecha y el motivo.
        JsonNode acceso = accesoEnEmpresa(e);
        assertThat(acceso.path("estado").asText()).isEqualTo("CERRADO");
        assertThat(acceso.path("cerradoEn").isNull()).isFalse();
        assertThat(acceso.path("motivoCierre").asText()).isEqualTo("OPERADOR_DESACTIVADO");
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/historial?tipo=SOPORTE", tokenOperador())
                .cuerpo().toString()).contains("OPERADOR_DESACTIVADO");
    }

    @Test
    void operadorQueCambiaDeRolPierdeTodosSusAccesos() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba a = nuevaEmpresa();
        EmpresaPrueba b = nuevaEmpresa();
        String tokenA = abrir(op, a);
        String tokenB = abrir(op, b);

        Respuesta rol = put_("/api/v1/plataforma/operadores/" + op.id() + "/rol", tokenOperador(),
                Map.of("rol", "VENTAS"));
        assertThat(rol.estado()).as(rol.cuerpo().toString()).isEqualTo(200);

        assertThat(get_("/api/v1/almacenes", tokenA).estado()).isEqualTo(401);
        assertThat(get_("/api/v1/almacenes", tokenB).estado()).isEqualTo(401);
        assertThat(accesoEnEmpresa(a).path("motivoCierre").asText()).isEqualTo("OPERADOR_CAMBIO_DE_ROL");
        assertThat(accesoEnEmpresa(b).path("motivoCierre").asText()).isEqualTo("OPERADOR_CAMBIO_DE_ROL");
    }

    @Test
    void tokenDeUnOperadorInactivoSinAccesoCerrado() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        String token = abrir(op, e);
        // La cuenta cambia por fuera de la API: el acceso sigue abierto en la base.
        sql(CONTROL, "UPDATE auth.usuario SET operador = false WHERE id = '" + op.id() + "'");

        Respuesta r = get_("/api/v1/almacenes", token);
        assertThat(r.estado()).isEqualTo(401);
        assertThat(r.codigo()).isEqualTo("ACCESO_SOPORTE_TERMINADO");
        assertThat(accesoEnEmpresa(e).path("estado").asText()).isEqualTo("ABIERTO");
    }
}
