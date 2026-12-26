package pe.gestion.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Cambio proteger-usuarios-y-roles: borrar un rol sin uso, exigir al menos un rol y ver los roles para asignarlos. */
class RolesEmpresaTest extends PruebaIntegracion {

    private static final String ROLES = "/api/v1/roles";
    private static final String USUARIOS = "/api/v1/usuarios";

    private EmpresaPrueba e;

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
    }

    // ---------- Borrado ----------

    @Test
    void seBorraUnRolSinPersonas() {
        String vendedor = rol("Vendedor", "VENTAS:VER", "VENTAS:CREAR");
        assertThat(delete_(ROLES + "/" + vendedor, e.token()).estado()).isEqualTo(204);
        assertThat(nombres(e.token())).doesNotContain("Vendedor");

        List<Map<String, Object>> registro = filas(baseDe(e.id()), "SELECT usuario_id, recurso_id, "
                + "cambios::text AS cambios FROM auditoria WHERE accion = 'ROLES.ROL_ELIMINADO'");
        assertThat(registro).hasSize(1);
        assertThat(registro.get(0).get("usuario_id")).isNotNull();
        assertThat(registro.get(0).get("recurso_id").toString()).isEqualTo(vendedor);
        assertThat(registro.get(0).get("cambios").toString()).contains("Vendedor", "VENTAS:VER", "VENTAS:CREAR");

        assertThat(rol("Vendedor", "VENTAS:VER")).as("el nombre queda libre").isNotEqualTo(vendedor);
    }

    @Test
    void unRolEnUsoNoSeBorra() {
        String cajero = rol("Cajero", "VENTAS:VER");
        persona("activa", cajero);
        String inactiva = persona("inactiva", cajero).texto("id");
        assertThat(patch_(USUARIOS + "/" + inactiva + "/estado", e.token(), Map.of("activo", false)).estado())
                .isEqualTo(204);

        Respuesta r = delete_(ROLES + "/" + cajero, e.token());
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("ROL_EN_USO");
        assertThat(r.cuerpo().path("personas").asInt()).isEqualTo(2);
        assertThat(nombres(e.token())).contains("Cajero");
    }

    @Test
    void unaInvitacionPendienteTambienUsaElRol() {
        String cajero = rol("Cajero", "VENTAS:VER");
        assertThat(post_(USUARIOS, e.token(), Map.of("correo", correoNuevo("pendiente"), "nombre", "Pendiente",
                "roles", Set.of(cajero))).estado()).isEqualTo(201);
        assertThat(delete_(ROLES + "/" + cajero, e.token()).codigo()).isEqualTo("ROL_EN_USO");
    }

    @Test
    void elRolDeSistemaNoSeBorra() {
        String administrador = id("Administrador");
        Respuesta r = delete_(ROLES + "/" + administrador, e.token());
        assertThat(r.estado()).isEqualTo(409);
        assertThat(r.codigo()).isNotEqualTo("ROL_EN_USO");
        assertThat(nombres(e.token())).contains("Administrador");
    }

    @Test
    void unRolQueNoExiste() {
        assertThat(delete_(ROLES + "/" + UUID.randomUUID(), e.token()).estado()).isEqualTo(404);
    }

    // ---------- Al menos un rol ----------

    @Test
    void invitarExigeUnRol() {
        String correo = correoNuevo("sinrol");
        exigeRoles(post_(USUARIOS, e.token(), Map.of("correo", correo, "nombre", "Sin rol", "roles", Set.of())));
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.usuario WHERE correo = '" + correo + "'")).isEmpty();
    }

    @Test
    void noSeQuitanTodosLosRoles() {
        String persona = persona("cajera", rol("Cajero", "VENTAS:VER")).texto("id");
        exigeRoles(put_(USUARIOS + "/" + persona + "/roles", e.token(), Map.of("roles", Set.of())));
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM usuario_rol WHERE usuario_id = '" + persona + "'")).hasSize(1);
    }

    // ---------- Consulta ----------

    @Test
    void quienGestionaUsuariosVeLosRolesPeroNoLosCambia() {
        String vacio = rol("Vacío", "VENTAS:VER");
        String token = tokenCon("gestor", rol("Gestor", "CONFIGURACION:USUARIOS"));
        Respuesta r = get_(ROLES, token);
        assertThat(r.estado()).isEqualTo(200);
        assertThat(nombres(token)).contains("Administrador", "Gestor", "Vacío");
        assertThat(r.cuerpo().get(0).path("permisos").isArray()).isTrue();

        assertThat(post_(ROLES, token, Map.of("nombre", "Otro", "permisos", Set.of("VENTAS:VER"))).estado())
                .isEqualTo(403);
        assertThat(put_(ROLES + "/" + vacio, token, Map.of("nombre", "Otro", "permisos", Set.of("VENTAS:VER")))
                .estado()).isEqualTo(403);
        assertThat(delete_(ROLES + "/" + vacio, token).estado()).isEqualTo(403);
    }

    @Test
    void sinPermisosDeConfiguracionNoSeVenLosRoles() {
        assertThat(get_(ROLES, tokenCon("cajera", rol("Cajero", "VENTAS:VER"))).estado()).isEqualTo(403);
    }

    @Test
    void quienEditaRolesLosSigueViendo() {
        assertThat(get_(ROLES, tokenCon("editora", rol("Editora", "CONFIGURACION:ROLES"))).estado()).isEqualTo(200);
    }

    // ---------- Ayudas ----------

    private static void exigeRoles(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(400);
        assertThat(r.cuerpo().path("errores").findValuesAsText("campo")).contains("roles");
    }

    private static String correoNuevo(String prefijo) {
        return prefijo + UUID.randomUUID().toString().substring(0, 8) + "@empresa.test";
    }

    private String rol(String nombre, String... permisos) {
        Respuesta r = post_(ROLES, e.token(), Map.of("nombre", nombre, "permisos", Set.of(permisos)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private String id(String nombre) {
        for (JsonNode r : get_(ROLES, e.token()).cuerpo()) {
            if (nombre.equals(r.path("nombre").asText())) return r.path("id").asText();
        }
        throw new IllegalStateException("No existe el rol " + nombre);
    }

    private List<String> nombres(String token) {
        return get_(ROLES, token).cuerpo().findValuesAsText("nombre");
    }

    private Respuesta persona(String prefijo, String rol) {
        Respuesta r = invitarYAceptar(e.token(), Map.of("correo", correoNuevo(prefijo), "nombre", prefijo,
                "roles", Set.of(rol)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r;
    }

    private String tokenCon(String prefijo, String rol) {
        return tokenEmpresa(persona(prefijo, rol).texto("correo"), CLAVE, e.id());
    }
}
