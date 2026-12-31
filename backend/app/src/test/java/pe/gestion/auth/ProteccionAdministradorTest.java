package pe.gestion.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio proteger-usuarios-y-roles: una empresa conserva siempre una persona administradora activa, y solo una
 * persona administradora da o quita ese rol.
 */
class ProteccionAdministradorTest extends PruebaIntegracion {

    private static final String USUARIOS = "/api/v1/usuarios";

    private record Persona(String id, String correo, String token) {}

    private EmpresaPrueba e;
    private String administrador;
    private String cajero;
    private String duena;

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
        administrador = idDeRol("Administrador");
        cajero = rol("Cajero", Set.of("VENTAS:VER"));
        duena = usuario(e.adminCorreo()).path("id").asText();
    }

    // ---------- Última persona administradora ----------

    @Test
    void noSeQuitaElRolALaUnicaAdministradora() {
        rechazada(cambiarRoles(e.token(), duena, cajero), 409, "ULTIMO_ADMINISTRADOR");
        assertThat(rolesDe(duena)).containsExactly("Administrador");
        assertThat(get_(USUARIOS, e.token()).estado()).isEqualTo(200);
    }

    @Test
    void noSeDesactivaALaUnicaAdministradora() {
        String renovacion = login(e.adminCorreo(), CLAVE).texto("tokenRenovacion");
        rechazada(desactivar(e.token(), duena), 409, "ULTIMO_ADMINISTRADOR");
        assertThat(estadoDe(duena)).isEqualTo("ACTIVO");
        assertThat(post_("/api/v1/auth/sesiones/renovacion", null, Map.of("tokenRenovacion", renovacion)).estado())
                .isEqualTo(200);
        assertThat(get_(USUARIOS, e.token()).estado()).as("conserva su sesión").isEqualTo(200);
    }

    @Test
    void unaAdministradoraPendienteNoCuenta() {
        assertThat(post_(USUARIOS, e.token(), Map.of("correo", correoNuevo("pendiente"), "nombre", "Pendiente",
                "roles", Set.of(administrador))).estado()).isEqualTo(201);
        rechazada(desactivar(e.token(), duena), 409, "ULTIMO_ADMINISTRADOR");
    }

    @Test
    void unaAdministradoraDesactivadaNoCuenta() {
        Persona otra = persona("otra", administrador);
        assertThat(desactivar(e.token(), otra.id()).estado()).isEqualTo(204);
        rechazada(cambiarRoles(e.token(), duena, cajero), 409, "ULTIMO_ADMINISTRADOR");
    }

    @Test
    void conOtraAdministradoraActivaSePuedeQuitarElRol() {
        Persona otra = persona("otra", administrador);
        assertThat(cambiarRoles(otra.token(), duena, cajero).estado()).isEqualTo(204);
        assertThat(rolesDe(otra.token(), duena)).containsExactly("Cajero");
    }

    @Test
    void agregarUnRolALaUnicaAdministradoraNoLaDesprotege() {
        assertThat(cambiarRoles(e.token(), duena, administrador, cajero).estado()).isEqualTo(204);
        String token = tokenEmpresa(e.adminCorreo(), CLAVE, e.id());
        assertThat(rolesDe(token, duena)).containsExactlyInAnyOrder("Administrador", "Cajero");
        rechazada(cambiarRoles(token, duena, cajero), 409, "ULTIMO_ADMINISTRADOR");
    }

    @Test
    void dosAdministradorasQueSeDesactivanALaVez() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            preparar();
            Persona otra = persona("otra", administrador);
            List<Respuesta> r = aLaVez(() -> desactivar(e.token(), otra.id()), () -> desactivar(otra.token(), duena));
            assertThat(r).as(r.toString()).filteredOn(x -> x.estado() == 204).hasSize(1);
            assertThat(administradorasActivas()).isEqualTo(1);
        }
    }

    @Test
    void dosAdministradorasQueSeQuitanElRolALaVez() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            preparar();
            Persona otra = persona("otra", administrador);
            List<Respuesta> r = aLaVez(() -> cambiarRoles(e.token(), otra.id(), cajero),
                    () -> desactivar(otra.token(), duena));
            assertThat(r).as(r.toString()).filteredOn(x -> x.estado() == 204).hasSize(1);
            assertThat(administradorasActivas()).isEqualTo(1);
        }
    }

    @Test
    void noSeCesaALaUnicaAdministradora() {
        Respuesta emp = empleado(duena);
        String turno = post_("/api/v1/personal/turnos", e.token(), Map.of("nombre", "Mañana", "horaInicio", "08:00",
                "horaFin", "16:00", "refrigerioMinutos", 0)).texto("id");
        java.time.LocalDate hoy = java.time.LocalDate.now();
        String horarios = "/api/v1/personal/horarios";
        String consulta = horarios + "?empleadoId=" + emp.id() + "&desde=" + hoy.plusDays(1) + "&hasta="
                + hoy.plusDays(6);
        post_(horarios, e.token(), Map.of("empleadoId", emp.id(), "turnoId", turno, "desde", hoy.toString(),
                "hasta", hoy.plusDays(6).toString()));
        int programados = get_(consulta, e.token()).cuerpo().path("dias").size();
        assertThat(programados).isPositive();
        Respuesta cese = cesar(emp);
        rechazada(cese, 409, "ULTIMO_ADMINISTRADOR");
        assertThat(get_("/api/v1/personal/empleados/" + emp.id(), e.token()).texto("estado")).isEqualTo("ACTIVO");
        assertThat(get_(consulta, e.token()).cuerpo().path("dias")).hasSize(programados);
        assertThat(estadoDe(duena)).isEqualTo("ACTIVO");
    }

    @Test
    void unCeseYUnaDesactivacionALaVez() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            preparar();
            Persona otra = persona("otra", administrador);
            Respuesta emp = empleado(otra.id());
            List<Respuesta> r = aLaVez(() -> cesar(emp), () -> desactivar(otra.token(), duena));
            // Si la desactivación llega primero, la dueña ya no es administradora al cesar: el cese se guarda sin
            // quitar el acceso (cambio separar-cese-y-acceso). Nunca quedan las dos sin acceso.
            Respuesta cese = r.get(0);
            if (cese.estado() == 200 && r.get(1).estado() < 300) {
                assertThat(cese.cuerpo().path("accesoPendiente").asBoolean()).as(r.toString()).isTrue();
            } else {
                assertThat(r).as(r.toString()).filteredOn(x -> x.estado() < 300).hasSize(1);
            }
            assertThat(administradorasActivas()).as(r.toString()).isEqualTo(1);
        }
    }

    @Test
    void conOtraAdministradoraSePuedeCesar() {
        Persona otra = persona("otra", administrador);
        Respuesta emp = empleado(otra.id());
        assertThat(cesar(emp).estado()).isEqualTo(200);
        assertThat(estadoDe(otra.id())).isEqualTo("INACTIVO");
    }

    @Test
    void cesarAUnaPersonaInvitadaCancelaSuInvitacion() {
        String correo = correoNuevo("pendiente");
        String id = post_(USUARIOS, e.token(), Map.of("correo", correo, "nombre", "Pendiente",
                "roles", Set.of(administrador))).texto("id");
        Respuesta emp = empleado(id);
        assertThat(cesar(emp).texto("estado")).isEqualTo("CESADO");
        assertThat(usuario(id).isMissingNode()).as("ya no aparece").isTrue();
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM usuario_rol WHERE usuario_id = '" + id + "'")).isEmpty();
        rechazada(aceptarInvitacion(correo, CLAVE), 410, "INVITACION_NO_VIGENTE");
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.membresia WHERE usuario_id = '" + id + "' AND empresa_id = '"
                + e.id() + "'")).isEmpty();
    }

    @Test
    void unCeseQueSeRepiteQuitaLosRolesQueQuedaron() throws Exception {
        String id = post_(USUARIOS, e.token(), Map.of("correo", correoNuevo("pendiente"), "nombre", "Pendiente",
                "roles", Set.of(cajero))).texto("id");
        Respuesta emp = empleado(id);
        // Como queda si un cese anterior canceló la invitación y falló antes de confirmarse en la empresa.
        try (java.sql.Connection c = java.sql.DriverManager.getConnection(urlBase(CONTROL), "postgres", "")) {
            c.createStatement().execute("DELETE FROM auth.membresia WHERE usuario_id = '" + id + "'");
        }
        assertThat(cesar(emp).texto("estado")).isEqualTo("CESADO");
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM usuario_rol WHERE usuario_id = '" + id + "'")).isEmpty();
    }

    @Test
    void unCeseYUnaAceptacionALaVezNoDejanAcceso() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            preparar();
            String correo = correoNuevo("alavez");
            String id = post_(USUARIOS, e.token(), Map.of("correo", correo, "nombre", "Pendiente",
                    "roles", Set.of(cajero))).texto("id");
            Respuesta emp = empleado(id);
            List<Respuesta> r = aLaVez(() -> cesar(emp), () -> aceptarInvitacion(correo, CLAVE));
            assertThat(r.get(0).estado()).as(r.toString()).isEqualTo(200);
            assertThat(filas(CONTROL, "SELECT 1 FROM auth.membresia WHERE activo AND usuario_id = '" + id
                    + "' AND empresa_id = '" + e.id() + "'")).as(r.toString()).isEmpty();
        }
    }

    // ---------- Asignación del rol Administrador ----------

    @Test
    void quienGestionaUsuariosNoSeHaceAdministrador() {
        Persona gestor = gestor();
        rechazada(cambiarRoles(gestor.token(), gestor.id(), administrador), 403, "SOLO_ADMINISTRADOR");
        assertThat(rolesDe(gestor.id())).containsExactly("Gestor");
    }

    @Test
    void quienGestionaUsuariosNoInvitaAdministradoras() {
        String token = gestor().token();
        String correo = correoNuevo("invitada");
        rechazada(post_(USUARIOS, token, Map.of("correo", correo, "nombre", "Invitada",
                "roles", Set.of(administrador, cajero))), 403, "SOLO_ADMINISTRADOR");
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.usuario WHERE correo = '" + correo + "'")).isEmpty();
        assertThat(usuario(correo).isMissingNode()).isTrue();
        assertThat(correoPlataforma.enviados).noneMatch(m -> correo.equalsIgnoreCase(m.para()));
    }

    @Test
    void quienGestionaUsuariosNoDesactivaNiQuitaElRolAUnaAdministradora() {
        Persona otra = persona("otra", administrador);
        String token = gestor().token();
        rechazada(desactivar(token, otra.id()), 403, "SOLO_ADMINISTRADOR");
        rechazada(cambiarRoles(token, otra.id(), cajero), 403, "SOLO_ADMINISTRADOR");
        assertThat(estadoDe(otra.id())).isEqualTo("ACTIVO");
        assertThat(rolesDe(otra.id())).containsExactly("Administrador");
    }

    @Test
    void quienGestionaUsuariosNoTocaLaInvitacionDeUnaAdministradora() {
        String correo = correoNuevo("pendiente");
        String id = post_(USUARIOS, e.token(), Map.of("correo", correo, "nombre", "Pendiente",
                "roles", Set.of(administrador))).texto("id");
        String token = gestor().token();
        rechazada(post_(USUARIOS, token, Map.of("correo", correo.toUpperCase(), "nombre", "Pendiente",
                "roles", Set.of(cajero))), 403, "SOLO_ADMINISTRADOR");
        rechazada(post_(USUARIOS, token, Map.of("correo", correo, "nombre", "Pendiente",
                "roles", Set.of(administrador))), 403, "SOLO_ADMINISTRADOR");
        rechazada(post_(USUARIOS + "/" + id + "/invitacion", token, null), 403, "SOLO_ADMINISTRADOR");
        rechazada(delete_(USUARIOS + "/" + id + "/invitacion", token), 403, "SOLO_ADMINISTRADOR");
        assertThat(rolesDe(id)).containsExactly("Administrador");
        assertThat(aceptarInvitacion(correo, CLAVE).estado()).as("su enlace sigue sirviendo").isEqualTo(200);
    }

    @Test
    void unaInvitacionRechazadaPorUnRolInexistenteConservaLaAnterior() {
        String correo = correoNuevo("pendiente");
        String id = post_(USUARIOS, e.token(), Map.of("correo", correo, "nombre", "Pendiente",
                "roles", Set.of(administrador))).texto("id");
        assertThat(post_(USUARIOS, e.token(), Map.of("correo", correo, "nombre", "Pendiente",
                "roles", Set.of(administrador, UUID.randomUUID().toString()))).estado()).isEqualTo(400);
        assertThat(estadoDe(id)).isEqualTo("PENDIENTE");
        assertThat(rolesDe(id)).containsExactly("Administrador");
        assertThat(aceptarInvitacion(correo, CLAVE).estado()).as("su enlace sigue sirviendo").isEqualTo(200);
    }

    @Test
    void dosInvitacionesALaVezNoQuitanElRolAdministrador() throws Exception {
        String token = gestor().token();
        for (int vuelta = 0; vuelta < 8; vuelta++) {
            String correo = correoNuevo("alavez");
            List<Respuesta> r = aLaVez(
                    () -> post_(USUARIOS, e.token(), Map.of("correo", correo, "nombre", "Invitada",
                            "roles", Set.of(administrador))),
                    () -> post_(USUARIOS, token, Map.of("correo", correo, "nombre", "Invitada",
                            "roles", Set.of(cajero))));
            assertThat(r.get(0).estado()).as(r.toString()).isEqualTo(201);
            assertThat(r.get(1).estado()).as(r.toString()).isIn(201, 403);
            assertThat(rolesDe(r.get(0).texto("id"))).containsExactly("Administrador");
            assertThat(delete_(USUARIOS + "/" + r.get(0).texto("id") + "/invitacion", e.token()).estado())
                    .isEqualTo(204);
        }
    }

    @Test
    void soloUnaAdministradoraReactivaAOtra() {
        Persona otra = persona("otra", administrador);
        String token = gestor().token();
        assertThat(desactivar(e.token(), otra.id()).estado()).isEqualTo(204);

        rechazada(activar(token, otra.id()), 403, "SOLO_ADMINISTRADOR");
        assertThat(estadoDe(otra.id())).isEqualTo("INACTIVO");
        assertThat(activar(e.token(), otra.id()).estado()).isEqualTo(204);
        assertThat(estadoDe(otra.id())).isEqualTo("ACTIVO");
    }

    @Test
    void quienGestionaUsuariosNoDaRolesQuePermitenEditarRoles() {
        String editor = rol("Editor de roles", Set.of("CONFIGURACION:ROLES"));
        Persona gestor = gestor();
        rechazada(cambiarRoles(gestor.token(), gestor.id(), idDeRol("Gestor"), editor), 403, "SOLO_ADMINISTRADOR");
        assertThat(rolesDe(gestor.id())).containsExactly("Gestor");
        String correo = correoNuevo("invitada");
        rechazada(post_(USUARIOS, gestor.token(), Map.of("correo", correo, "nombre", "Invitada",
                "roles", Set.of(editor))), 403, "SOLO_ADMINISTRADOR");
        assertThat(usuario(correo).isMissingNode()).isTrue();

        assertThat(cambiarRoles(e.token(), gestor.id(), editor).estado()).as("una administradora sí").isEqualTo(204);
        assertThat(rolesDe(gestor.id())).containsExactly("Editor de roles");
    }

    @Test
    void quienGestionaUsuariosNoDevuelveUnRolQuePermiteEditarRoles() {
        String editor = rol("Editor de roles", Set.of("CONFIGURACION:ROLES"));
        Persona otra = persona("editora", editor);
        String token = gestor().token();
        assertThat(desactivar(token, otra.id()).estado()).as("quitar el acceso no da poder").isEqualTo(204);
        rechazada(activar(token, otra.id()), 403, "SOLO_ADMINISTRADOR");
        assertThat(estadoDe(otra.id())).isEqualTo("INACTIVO");
        assertThat(activar(e.token(), otra.id()).estado()).isEqualTo(204);

        // El plan de la prueba admite tres personas.
        assertThat(desactivar(e.token(), otra.id()).estado()).isEqualTo(204);
        Respuesta invitada = post_(USUARIOS, e.token(), Map.of("correo", correoNuevo("pendiente"), "nombre",
                "Pendiente", "roles", Set.of(editor)));
        assertThat(invitada.estado()).as(invitada.cuerpo().toString()).isEqualTo(201);
        String pendiente = invitada.texto("id");
        rechazada(post_(USUARIOS + "/" + pendiente + "/invitacion", token, null), 403, "SOLO_ADMINISTRADOR");
        assertThat(post_(USUARIOS + "/" + pendiente + "/invitacion", e.token(), null).estado()).isLessThan(300);
    }

    @Test
    void quienGestionaUsuariosCambiaLosOtrosRolesDeQuienEditaRoles() {
        String editor = rol("Editor de roles", Set.of("CONFIGURACION:ROLES"));
        Persona otra = persona("editora", editor);
        String token = gestor().token();
        assertThat(cambiarRoles(token, otra.id(), editor, cajero).estado()).as("no se lo da: ya lo tenía")
                .isEqualTo(204);
        assertThat(cambiarRoles(token, otra.id(), cajero).estado()).isEqualTo(204);
        rechazada(cambiarRoles(token, otra.id(), editor, cajero), 403, "SOLO_ADMINISTRADOR");
        assertThat(rolesDe(otra.id())).containsExactly("Cajero");
    }

    @Test
    void quienGestionaUsuariosAsignaLosDemasRoles() {
        String almacen = rol("Almacén", Set.of("INVENTARIO:VER"));
        Persona c = persona("cajera", cajero);
        String token = gestor().token();
        assertThat(cambiarRoles(token, c.id(), almacen).estado()).isEqualTo(204);
        assertThat(rolesDe(c.id())).containsExactly("Almacén");
        assertThat(desactivar(token, c.id()).estado()).isEqualTo(204);
        assertThat(activar(token, c.id()).estado()).isEqualTo(204);
        assertThat(estadoDe(c.id())).isEqualTo("ACTIVO");
    }

    // ---------- Ayudas ----------

    private static void rechazada(Respuesta r, int estado, String codigo) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(estado);
        assertThat(r.codigo()).isEqualTo(codigo);
    }

    private static String correoNuevo(String prefijo) {
        return prefijo + UUID.randomUUID().toString().substring(0, 8) + "@empresa.test";
    }

    private String rol(String nombre, Set<String> permisos) {
        Respuesta r = post_("/api/v1/roles", e.token(), Map.of("nombre", nombre, "permisos", permisos));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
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

    private Persona gestor() {
        return persona("gestor", rol("Gestor", Set.of("CONFIGURACION:USUARIOS")));
    }

    private Respuesta cambiarRoles(String token, String usuario, String... roles) {
        return put_(USUARIOS + "/" + usuario + "/roles", token, Map.of("roles", Set.of(roles)));
    }

    private Respuesta desactivar(String token, String usuario) {
        return patch_(USUARIOS + "/" + usuario + "/estado", token, Map.of("activo", false));
    }

    private Respuesta activar(String token, String usuario) {
        return patch_(USUARIOS + "/" + usuario + "/estado", token, Map.of("activo", true));
    }

    private JsonNode usuario(String idOCorreo) {
        return usuario(e.token(), idOCorreo);
    }

    private JsonNode usuario(String token, String idOCorreo) {
        for (JsonNode u : get_(USUARIOS, token).cuerpo()) {
            if (idOCorreo.equals(u.path("id").asText()) || idOCorreo.equalsIgnoreCase(u.path("correo").asText())) {
                return u;
            }
        }
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    private List<String> rolesDe(String usuario) {
        return rolesDe(e.token(), usuario);
    }

    private List<String> rolesDe(String token, String usuario) {
        List<String> nombres = new java.util.ArrayList<>();
        usuario(token, usuario).path("roles").forEach(r -> nombres.add(r.asText()));
        return nombres;
    }

    private String estadoDe(String usuario) {
        return usuario(usuario).path("estado").asText();
    }

    private long administradorasActivas() {
        Set<String> conRol = new java.util.HashSet<>();
        filas(baseDe(e.id()), "SELECT usuario_id FROM usuario_rol WHERE rol_id = '" + administrador + "'")
                .forEach(f -> conRol.add(f.get("usuario_id").toString()));
        return filas(CONTROL, "SELECT usuario_id FROM auth.membresia WHERE activo AND empresa_id = '" + e.id() + "'")
                .stream().filter(f -> conRol.contains(f.get("usuario_id").toString())).count();
    }

    private Respuesta empleado(String usuario) {
        String puesto = post_("/api/v1/personal/puestos", e.token(), Map.of("nombre", "Encargado",
                "tipoRemuneracion", "MENSUAL", "montoBase", 1500)).texto("id");
        Respuesta r = post_("/api/v1/personal/empleados", e.token(), Map.of("tipoDocumento", "DNI",
                "numeroDocumento", "40111222", "nombres", "Rosa", "apellidos", "Prueba",
                "fechaIngreso", java.time.LocalDate.now().minusMonths(2).toString(), "puestoId", puesto,
                "usuarioId", usuario));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r;
    }

    private Respuesta cesar(Respuesta empleado) {
        return post_("/api/v1/personal/empleados/" + empleado.id() + "/cese", e.token(), Map.of("motivo", "Renuncia"));
    }

    private static List<Respuesta> aLaVez(java.util.concurrent.Callable<Respuesta> a,
                                          java.util.concurrent.Callable<Respuesta> b) throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        CountDownLatch salida = new CountDownLatch(1);
        try {
            Future<Respuesta> fa = hilos.submit(() -> { salida.await(); return a.call(); });
            Future<Respuesta> fb = hilos.submit(() -> { salida.await(); return b.call(); });
            salida.countDown();
            return List.of(fa.get(60, TimeUnit.SECONDS), fb.get(60, TimeUnit.SECONDS));
        } finally {
            hilos.shutdownNow();
        }
    }
}
