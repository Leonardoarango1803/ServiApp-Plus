package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 1.2 a 1.4: escenarios del spec plataforma/operadores. */
class OperadoresTest extends PruebaBackoffice {

    private JsonNode claims(String token) {
        try {
            return mapper.readTree(new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]),
                    StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void operadorInicialEsAdministrador() {
        JsonNode c = claims(tokenOperador());
        assertThat(c.path("plataforma").asBoolean()).isTrue();
        assertThat(c.path("rolOperador").asText()).isEqualTo("ADMIN");
        JsonNode lista = get_("/api/v1/plataforma/operadores", tokenOperador()).cuerpo();
        assertThat(lista.findValuesAsText("correo")).contains(OPERADOR);
    }

    @Test
    void crearOperadorDeSoporte() {
        OperadorPrueba luis = operador("SOPORTE");
        assertThat(claims(luis.token()).path("rolOperador").asText()).isEqualTo("SOPORTE");
        assertThat(get_("/api/v1/plataforma/empresas", luis.token()).estado()).isEqualTo(200);
        // Correo repetido
        assertThat(post_("/api/v1/plataforma/operadores", tokenOperador(), Map.of("correo", luis.correo(),
                "nombre", "Otro", "rol", "VENTAS", "clave", CLAVE)).codigo()).isEqualTo("OPERADOR_DUPLICADO");
        // Rol no válido
        assertThat(post_("/api/v1/plataforma/operadores", tokenOperador(), Map.of("correo", "x" + luis.correo(),
                "nombre", "Otro", "rol", "JEFE", "clave", CLAVE)).estado()).isEqualTo(400);
    }

    @Test
    void usuarioDeEmpresaPuedeSerOperador() {
        EmpresaPrueba e = nuevaEmpresa();
        // Solo se promueve una cuenta con el correo verificado (por ejemplo, tras aceptar una invitación).
        sql(CONTROL, "UPDATE auth.usuario SET correo_verificado = true WHERE correo = '" + e.adminCorreo() + "'");
        Respuesta r = post_("/api/v1/plataforma/operadores", tokenOperador(), Map.of("correo", e.adminCorreo(),
                "nombre", "Dueño y vendedor", "rol", "VENTAS", "clave", CLAVE));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        String token = login(e.adminCorreo(), CLAVE).texto("tokenAcceso");
        assertThat(claims(token).path("rolOperador").asText()).isEqualTo("VENTAS");
        // Sigue entrando a su empresa
        assertThat(get_("/api/v1/productos", tokenEmpresa(e.adminCorreo(), CLAVE, e.id())).estado()).isEqualTo(200);
    }

    @Test
    void desactivarAlUltimoAdministrador() {
        UUID admin = UUID.fromString(get_("/api/v1/plataforma/operadores", tokenOperador()).cuerpo().findParents("correo")
                .stream().filter(o -> o.path("correo").asText().equals(OPERADOR)).findFirst().orElseThrow()
                .path("id").asText());
        Respuesta cambio = put_("/api/v1/plataforma/operadores/" + admin + "/rol", tokenOperador(), Map.of("rol", "VENTAS"));
        assertThat(cambio.estado()).isEqualTo(409);
        assertThat(cambio.codigo()).isEqualTo("ULTIMO_ADMINISTRADOR");
        assertThat(patch_("/api/v1/plataforma/operadores/" + admin + "/estado", tokenOperador(), Map.of("activo", false)).codigo())
                .isEqualTo("ULTIMO_ADMINISTRADOR");
    }

    @Test
    void operadorDesactivado() {
        OperadorPrueba op = operador("VENTAS");
        String renovacion = login(op.correo(), CLAVE).texto("tokenRenovacion");
        Respuesta r = patch_("/api/v1/plataforma/operadores/" + op.id() + "/estado", tokenOperador(), Map.of("activo", false));
        assertThat(r.estado()).isEqualTo(200);
        assertThat(r.cuerpo().path("activo").asBoolean()).isFalse();
        assertThat(post_("/api/v1/auth/sesiones/renovacion", null, Map.of("tokenRenovacion", renovacion)).estado()).isEqualTo(401);
        String nuevo = login(op.correo(), CLAVE).texto("tokenAcceso");
        assertThat(get_("/api/v1/plataforma/empresas", nuevo).estado()).isEqualTo(403);
        // Se reactiva y recupera el acceso
        patch_("/api/v1/plataforma/operadores/" + op.id() + "/estado", tokenOperador(), Map.of("activo", true));
        assertThat(get_("/api/v1/plataforma/empresas", login(op.correo(), CLAVE).texto("tokenAcceso")).estado())
                .isEqualTo(200);
    }

    @Test
    void permisosPorRol() {
        OperadorPrueba ventas = operador("VENTAS");
        OperadorPrueba soporte = operador("SOPORTE");
        EmpresaPrueba e = empresaConPlan("BASICO");

        // Ventas no edita planes ni parámetros ni el cronograma ni los operadores
        assertThat(put_("/api/v1/plataforma/planes/BASICO", ventas.token(), Map.of("nombre", "Básico", "precio", 1,
                "modulos", java.util.Set.of("INVENTARIO"))).estado()).isEqualTo(403);
        assertThat(get_("/api/v1/plataforma/parametros", ventas.token()).estado()).isEqualTo(403);
        assertThat(get_("/api/v1/plataforma/cronograma-tributario?anio=2027", ventas.token()).estado()).isEqualTo(403);
        assertThat(get_("/api/v1/plataforma/operadores", soporte.token()).estado()).isEqualTo(403);
        assertThat(post_("/api/v1/plataforma/migraciones/ejecucion", soporte.token(), null).estado()).isEqualTo(403);

        // Soporte no registra pagos; ventas sí, y queda como autor
        assertThat(pagar(e.id(), soporte.token(), "BASICO", 49.90, null, null).estado()).isEqualTo(403);
        Respuesta pago = pagar(e.id(), ventas.token(), "BASICO", 49.90, null, null);
        assertThat(pago.estado()).as(pago.cuerpo().toString()).isEqualTo(201);
        assertThat(pago.texto("operadorId")).isEqualTo(ventas.id().toString());
        // Solo ADMIN anula
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/pagos/" + pago.id() + "/anulacion",
                ventas.token(), Map.of("motivo", "x")).estado()).isEqualTo(403);

        // Soporte ve, anota y reintenta; ventas suspende
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/historial", soporte.token()).estado()).isEqualTo(200);
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/notas", soporte.token(),
                Map.of("texto", "Llamó por el kárdex")).estado()).isEqualTo(201);
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/suspension", soporte.token(),
                Map.of("motivo", "x")).estado()).isEqualTo(403);
        Respuesta susp = post_("/api/v1/plataforma/empresas/" + e.id() + "/suspension", ventas.token(),
                Map.of("motivo", "Pedido del cliente"));
        assertThat(susp.texto("estado")).isEqualTo("SUSPENDIDA");
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/soporte", ventas.token(),
                Map.of("motivo", "x", "minutos", 30)).estado()).isEqualTo(403);
    }
}
