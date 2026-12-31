package pe.gestion.personal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio separar-cese-y-acceso (#17): Personal no da un camino para quitar accesos que Usuarios no permitiría. Vincular
 * un usuario pide gestionar usuarios, y el cese quita el acceso solo si quien cesa podría quitarlo desde Usuarios.
 */
class CeseYAccesoTest extends PruebaIntegracion {

    private static final String USUARIOS = "/api/v1/usuarios";
    private static final String EMPLEADOS = "/api/v1/personal/empleados";

    private record Persona(String id, String correo, String token) {}

    private EmpresaPrueba e;
    private String puesto;
    private int documento = 40100000;

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
        puesto = exigir(post_("/api/v1/personal/puestos", e.token(), Map.of("nombre", "Vendedor",
                "tipoRemuneracion", "MENSUAL", "montoBase", 1200)), 201).path("id").asText();
    }

    // ---------- Permiso para vincular un usuario ----------

    @Test
    void vincularSinPermiso() {
        Persona encargado = encargado();
        Persona cajero = persona("cajero", rol("Cajero", Set.of("VENTAS:VER")));
        Map<String, Object> datos = datos("Luis");
        datos.put("usuarioId", cajero.id());
        Respuesta r = post_(EMPLEADOS, encargado.token(), datos);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM empleado WHERE numero_documento = '"
                + datos.get("numeroDocumento") + "'")).isEmpty();

        String sinVinculo = exigir(post_(EMPLEADOS, encargado.token(), datos("Ana")), 201).path("id").asText();
        Map<String, Object> edicion = datos("Ana");
        edicion.put("usuarioId", cajero.id());
        Respuesta editar = put_(EMPLEADOS + "/" + sinVinculo, encargado.token(), edicion);
        assertThat(editar.estado()).as(editar.cuerpo().toString()).isEqualTo(403);
        assertThat(empleado(sinVinculo).has("usuarioId")).isFalse();
    }

    @Test
    void quitarElVinculoSinPermiso() {
        Persona encargado = encargado();
        Persona cajero = persona("cajero", rol("Cajero", Set.of("VENTAS:VER")));
        String emp = vinculado("Luis", cajero.id());
        Map<String, Object> edicion = datos("Luis");
        edicion.put("telefono", "987654321");
        Respuesta r = put_(EMPLEADOS + "/" + emp, encargado.token(), edicion);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(empleado(emp).path("usuarioId").asText()).isEqualTo(cajero.id());
        assertThat(empleado(emp).has("telefono")).isFalse();
    }

    @Test
    void editarSinTocarElVinculo() {
        Persona encargado = encargado();
        Persona cajero = persona("cajero", rol("Cajero", Set.of("VENTAS:VER")));
        String emp = vinculado("Luis", cajero.id());
        Map<String, Object> edicion = datos("Luis");
        edicion.put("telefono", "987654321");
        edicion.put("usuarioId", cajero.id());
        Respuesta r = put_(EMPLEADOS + "/" + emp, encargado.token(), edicion);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(empleado(emp).path("telefono").asText()).isEqualTo("987654321");
    }

    /** Revisión de seguridad: quien gestiona usuarios sin ser administradora no vincula ni desvincula a una. */
    @Test
    void quienNoEsAdministradoraNoVinculaAUnaAdministradora() {
        Persona gestor = persona("gestor", rol("Gestor", Set.of("PERSONAL:VER", "PERSONAL:EDITAR",
                "CONFIGURACION:USUARIOS")));
        String duena = usuario(e.adminCorreo()).path("id").asText();
        Map<String, Object> datos = datos("Pedro");
        datos.put("usuarioId", duena);
        Respuesta r = post_(EMPLEADOS, gestor.token(), datos);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("SOLO_ADMINISTRADOR");
        String emp = vinculado("Dueña", duena);
        Respuesta quitar = put_(EMPLEADOS + "/" + emp, gestor.token(), datos("Dueña"));
        assertThat(quitar.estado()).as(quitar.cuerpo().toString()).isEqualTo(403);
        assertThat(empleado(emp).path("usuarioId").asText()).isEqualTo(duena);
    }

    // ---------- Acceso pendiente tras el cese ----------

    @Test
    void ceseSinPermisoParaGestionarUsuarios() {
        Persona encargado = encargado();
        Persona cajero = persona("cajero", rol("Cajero", Set.of("VENTAS:VER")));
        String emp = vinculado("Luis", cajero.id());
        Respuesta cese = cesar(encargado.token(), emp);
        assertThat(cese.estado()).as(cese.cuerpo().toString()).isEqualTo(200);
        assertThat(cese.texto("estado")).isEqualTo("CESADO");
        assertThat(cese.cuerpo().path("accesoPendiente").asBoolean()).isTrue();
        assertThat(estadoDe(cajero.id())).isEqualTo("ACTIVO");
        assertThat(tokenEmpresa(cajero.correo(), CLAVE, e.id())).isNotBlank();
        assertThat(empleado(emp).path("accesoPendiente").asBoolean()).isTrue();
        assertThat(auditoria("USUARIOS.USUARIO_DESACTIVADO")).isEmpty();

        // Completar el acceso pendiente desde Usuarios.
        Respuesta desactivar = patch_(USUARIOS + "/" + cajero.id() + "/estado", e.token(), Map.of("activo", false));
        assertThat(desactivar.estado()).as(desactivar.cuerpo().toString()).isLessThan(300);
        assertThat(empleado(emp).path("accesoPendiente").asBoolean()).isFalse();
    }

    @Test
    void ceseDeUnaAdministradoraPorQuienNoLoEs() {
        Persona gestor = persona("gestor", rol("Gestor", Set.of("PERSONAL:VER", "PERSONAL:EDITAR",
                "CONFIGURACION:USUARIOS")));
        Persona otra = persona("otra", idDeRol("Administrador"));
        String emp = vinculado("Rosa", otra.id());
        Respuesta cese = cesar(gestor.token(), emp);
        assertThat(cese.estado()).as(cese.cuerpo().toString()).isEqualTo(200);
        assertThat(cese.texto("estado")).isEqualTo("CESADO");
        assertThat(cese.cuerpo().path("accesoPendiente").asBoolean()).isTrue();
        assertThat(estadoDe(otra.id())).isEqualTo("ACTIVO");
    }

    @Test
    void invitacionPendienteSinPermiso() {
        Persona encargado = encargado();
        String correo = correoNuevo("pendiente");
        String id = exigir(post_(USUARIOS, e.token(), Map.of("correo", correo, "nombre", "Pendiente",
                "roles", Set.of(rol("Cajero", Set.of("VENTAS:VER"))))), 201).path("id").asText();
        String emp = vinculado("Luis", id);
        Respuesta cese = cesar(encargado.token(), emp);
        assertThat(cese.texto("estado")).as(cese.cuerpo().toString()).isEqualTo("CESADO");
        assertThat(cese.cuerpo().path("accesoPendiente").asBoolean()).isTrue();
        assertThat(auditoria("USUARIOS.INVITACION_CANCELADA")).isEmpty();
        assertThat(aceptarInvitacion(correo, CLAVE).estado()).as("su invitación sigue vigente").isEqualTo(200);
    }

    @Test
    void laUnicaAdministradoraCesadaPorQuienNoPuedeQuitarleElAcceso() {
        Persona encargado = encargado();
        String duena = usuario(e.adminCorreo()).path("id").asText();
        String emp = vinculado("Dueña", duena);
        Respuesta cese = cesar(encargado.token(), emp);
        assertThat(cese.estado()).as(cese.cuerpo().toString()).isEqualTo(200);
        assertThat(cese.texto("estado")).isEqualTo("CESADO");
        assertThat(cese.cuerpo().path("accesoPendiente").asBoolean()).isTrue();
        assertThat(estadoDe(duena)).isEqualTo("ACTIVO");
        assertThat(get_(USUARIOS, e.token()).estado()).as("conserva su acceso").isEqualTo(200);
    }

    @Test
    void quienGestionaUsuariosCesaYQuitaElAccesoConAuditoria() {
        Persona gestor = persona("gestor", rol("Gestor", Set.of("PERSONAL:VER", "PERSONAL:EDITAR",
                "CONFIGURACION:USUARIOS")));
        Persona cajero = persona("cajero", rol("Cajero", Set.of("VENTAS:VER")));
        String emp = vinculado("Luis", cajero.id());
        Respuesta cese = cesar(gestor.token(), emp);
        assertThat(cese.estado()).as(cese.cuerpo().toString()).isEqualTo(200);
        assertThat(cese.cuerpo().path("accesoPendiente").asBoolean()).isFalse();
        assertThat(estadoDe(cajero.id())).isEqualTo("INACTIVO");
        List<Map<String, Object>> a = auditoria("USUARIOS.USUARIO_DESACTIVADO");
        assertThat(a).hasSize(1);
        assertThat(a.get(0).get("recurso_id")).hasToString(cajero.id());
        assertThat(a.get(0).get("usuario_id")).hasToString(gestor.id());
    }

    @Test
    void elCeseDeUnaInvitadaQuedaAuditado() {
        String id = exigir(post_(USUARIOS, e.token(), Map.of("correo", correoNuevo("pendiente"), "nombre",
                "Pendiente", "roles", Set.of(rol("Cajero", Set.of("VENTAS:VER"))))), 201).path("id").asText();
        String emp = vinculado("Luis", id);
        Respuesta cese = cesar(e.token(), emp);
        assertThat(cese.estado()).as(cese.cuerpo().toString()).isEqualTo(200);
        assertThat(cese.cuerpo().path("accesoPendiente").asBoolean()).isFalse();
        List<Map<String, Object>> a = auditoria("USUARIOS.INVITACION_CANCELADA");
        assertThat(a).hasSize(1);
        assertThat(a.get(0).get("recurso_id")).hasToString(id);
        assertThat(auditoria("USUARIOS.USUARIO_DESACTIVADO")).isEmpty();
    }

    @Test
    void conOtraFichaActivaNoHayAccesoPendiente() {
        Persona encargado = encargado();
        Persona cajero = persona("cajero", rol("Cajero", Set.of("VENTAS:VER")));
        String emp = vinculado("Luis", cajero.id());
        assertThat(cesar(encargado.token(), emp).cuerpo().path("accesoPendiente").asBoolean()).isTrue();
        vinculado("Luis", cajero.id());
        assertThat(empleado(emp).path("accesoPendiente").asBoolean()).isFalse();
    }

    // ---------- Ayudas ----------

    private static JsonNode exigir(Respuesta r, int estado) {
        assertThat(r.estado()).as(String.valueOf(r.cuerpo())).isEqualTo(estado);
        return r.cuerpo();
    }

    private Persona encargado() {
        return persona("encargado", rol("Encargado", Set.of("PERSONAL:VER", "PERSONAL:EDITAR")));
    }

    private static String correoNuevo(String prefijo) {
        return prefijo + UUID.randomUUID().toString().substring(0, 8) + "@empresa.test";
    }

    private String rol(String nombre, Set<String> permisos) {
        return exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", nombre, "permisos", permisos)), 201)
                .path("id").asText();
    }

    private String idDeRol(String nombre) {
        for (JsonNode r : get_("/api/v1/roles", e.token()).cuerpo()) {
            if (nombre.equals(r.path("nombre").asText())) return r.path("id").asText();
        }
        throw new IllegalStateException("No existe el rol " + nombre);
    }

    private Persona persona(String prefijo, String rol) {
        String correo = correoNuevo(prefijo);
        Respuesta r = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", prefijo, "roles", Set.of(rol)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return new Persona(r.texto("id"), correo, tokenEmpresa(correo, CLAVE, e.id()));
    }

    private Map<String, Object> datos(String nombre) {
        return new HashMap<>(Map.of("tipoDocumento", "DNI", "numeroDocumento", String.valueOf(documento++),
                "nombres", nombre, "apellidos", "Prueba", "fechaIngreso", "2026-01-01", "puestoId", puesto));
    }

    private String vinculado(String nombre, String usuario) {
        Map<String, Object> d = datos(nombre);
        d.put("usuarioId", usuario);
        return exigir(post_(EMPLEADOS, e.token(), d), 201).path("id").asText();
    }

    private JsonNode empleado(String id) {
        return exigir(get_(EMPLEADOS + "/" + id, e.token()), 200);
    }

    private Respuesta cesar(String token, String emp) {
        return post_(EMPLEADOS + "/" + emp + "/cese", token, Map.of("motivo", "Renuncia"));
    }

    private JsonNode usuario(String idOCorreo) {
        for (JsonNode u : get_(USUARIOS, e.token()).cuerpo()) {
            if (idOCorreo.equals(u.path("id").asText()) || idOCorreo.equalsIgnoreCase(u.path("correo").asText())) {
                return u;
            }
        }
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    private String estadoDe(String usuario) {
        return usuario(usuario).path("estado").asText();
    }

    private List<Map<String, Object>> auditoria(String codigo) {
        return filas(baseDe(e.id()), "SELECT recurso_id, usuario_id FROM auditoria WHERE accion = '" + codigo + "'");
    }
}
