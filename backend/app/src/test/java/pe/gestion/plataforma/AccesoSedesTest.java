package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.soporte.EsquemaAnterior;

/** Sedes asignadas a cada usuario, sede por defecto y acceso a todas las sedes. */
class AccesoSedesTest extends PruebaBackoffice {

    @Autowired MigradorEmpresas migrador;
    @Autowired SedeConsulta sedes;
    @Autowired pe.gestion.plataforma.modulos.SincronizadorModulos sincronizador;

    record Usuario(String id, String token) {}

    private Usuario usuarioCon(EmpresaPrueba e, String nombre, String... permisos) {
        Respuesta rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol " + nombre, "permisos", Set.of(permisos)));
        assertThat(rol.estado()).as(rol.cuerpo().toString()).isEqualTo(201);
        String correo = nombre.toLowerCase() + e.ruc() + "@empresa.test";
        Respuesta u = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre,
                "claveTemporal", CLAVE, "roles", Set.of(rol.texto("id"))));
        assertThat(u.estado()).as(u.cuerpo().toString()).isEqualTo(201);
        return new Usuario(u.texto("id"), tokenEmpresa(correo, CLAVE, e.id()));
    }

    private String crearSede(EmpresaPrueba e, String codigo) {
        Respuesta r = post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", "Sede " + codigo,
                "direccion", "Av. " + codigo, "telefono", "014445566"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(r.texto("telefono")).isEqualTo("014445566");
        return r.texto("id");
    }

    private String principal(EmpresaPrueba e) {
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) return s.path("id").asText();
        }
        throw new AssertionError("Sin sede principal");
    }

    private Respuesta crearAlmacen(String token, String codigo, String sedeId) {
        Map<String, Object> cuerpo = new java.util.HashMap<>(Map.of("codigo", codigo, "nombre", "Almacén " + codigo,
                "tipo", "SECUNDARIO"));
        if (sedeId != null) cuerpo.put("sedeId", sedeId);
        return post_("/api/v1/almacenes", token, cuerpo);
    }

    private static List<String> ids(JsonNode lista) {
        List<String> ids = new ArrayList<>();
        lista.forEach(n -> ids.add(n.path("id").asText()));
        return ids;
    }

    @Test
    void elAdministradorTieneAccesoATodasLasSedes() {
        EmpresaPrueba e = nuevaEmpresa();
        String miraflores = crearSede(e, "MIRAFLORES");
        assertThat(get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").toString())
                .contains("CONFIGURACION:TODAS_LAS_SEDES");
        // Asignado solo a la principal (no tiene filas), opera igual en otra sede.
        Respuesta a = crearAlmacen(e.token(), "ALM-MIR", miraflores);
        assertThat(a.estado()).as(a.cuerpo().toString()).isEqualTo(201);
        assertThat(a.texto("sedeId")).isEqualTo(miraflores);
        assertThat(ids(get_("/api/v1/sedes", e.token()).cuerpo())).containsExactlyInAnyOrder(principal(e), miraflores);

        // Una empresa existente, sin el permiso, lo recibe al sincronizar sus módulos.
        String base = baseDe(e.id());
        String sinPermiso = "DELETE FROM rol_permiso WHERE permiso = 'CONFIGURACION:TODAS_LAS_SEDES'";
        sql(base, sinPermiso);
        sincronizador.sincronizar(e.id());
        assertThat(filas(base, "SELECT r.nombre FROM rol_permiso p JOIN rol r ON r.id = p.rol_id "
                + "WHERE p.permiso = 'CONFIGURACION:TODAS_LAS_SEDES'")).extracting(f -> f.get("nombre"))
                .containsExactly("Administrador");
    }

    @Test
    void usuarioInvitadoQuedaEnLaPrincipalHastaQueSeLeAsignenSedes() {
        EmpresaPrueba e = nuevaEmpresa();
        // El plan de prueba admite 3 almacenes; esta prueba crea más.
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(),
                Map.of("plan", "PRO")).estado()).isLessThan(300);
        String principal = principal(e);
        String miraflores = crearSede(e, "MIRAFLORES");
        Usuario cajera = usuarioCon(e, "Cajera", "ALMACENES:VER", "ALMACENES:EDITAR");

        assertThat(filas(baseDe(e.id()), "SELECT sede_id::text AS s FROM usuario_sede WHERE por_defecto AND usuario_id = '"
                + cajera.id() + "'")).as("asignación creada al invitarla").extracting(f -> f.get("s")).containsExactly(principal);
        JsonNode mias = get_("/api/v1/sedes", cajera.token()).cuerpo();
        assertThat(ids(mias)).containsExactly(principal);
        assertThat(mias.get(0).path("porDefecto").asBoolean()).isTrue();
        assertThat(get_("/api/v1/usuarios/" + cajera.id() + "/sedes", e.token()).cuerpo().path("sedePorDefectoId")
                .asText()).isEqualTo(principal);

        // Sin indicar sede usa su sede por defecto; una sede ajena da 403.
        assertThat(crearAlmacen(cajera.token(), "ALM-1", null).texto("sedeId")).isEqualTo(principal);
        Respuesta ajena = crearAlmacen(cajera.token(), "ALM-2", miraflores);
        assertThat(ajena.estado()).isEqualTo(403);
        assertThat(ajena.codigo()).isEqualTo("SEDE_NO_PERMITIDA");
        Respuesta todas = get_("/api/v1/sedes?todas=true", cajera.token());
        assertThat(todas.estado()).isEqualTo(403);

        // Se le asignan dos sedes con Miraflores por defecto.
        Respuesta asignada = put_("/api/v1/usuarios/" + cajera.id() + "/sedes", e.token(),
                Map.of("sedeIds", List.of(principal, miraflores), "sedePorDefectoId", miraflores));
        assertThat(asignada.estado()).as(asignada.cuerpo().toString()).isEqualTo(200);
        assertThat(asignada.texto("sedePorDefectoId")).isEqualTo(miraflores);
        assertThat(crearAlmacen(cajera.token(), "ALM-3", null).texto("sedeId")).isEqualTo(miraflores);
        assertThat(crearAlmacen(cajera.token(), "ALM-4", principal).estado()).isEqualTo(201);
        JsonNode ahora = get_("/api/v1/sedes", cajera.token()).cuerpo();
        assertThat(ids(ahora)).containsExactlyInAnyOrder(principal, miraflores);
    }

    @Test
    void soporteYProcesosNoSeLimitanPorSede() {
        EmpresaPrueba e = nuevaEmpresa();
        String principal = principal(e);
        String miraflores = crearSede(e, "MIRAFLORES");

        Respuesta acceso = post_("/api/v1/plataforma/empresas/" + e.id() + "/soporte", operador("SOPORTE").token(),
                Map.of("motivo", "Revisar sedes", "minutos", 30, "modo", "LECTURA"));
        assertThat(acceso.estado()).as(acceso.cuerpo().toString()).isEqualTo(201);
        assertThat(ids(get_("/api/v1/sedes", acceso.texto("token")).cuerpo()))
                .containsExactlyInAnyOrder(principal, miraflores);

        // Un proceso programado no tiene usuario: usa la principal por defecto y cualquier sede.
        ContextoEmpresa.ejecutarComo(e.id(), () -> {
            assertThat(sedes.resolver(null)).hasToString(principal);
            assertThat(sedes.resolverParaEscribir(UUID.fromString(miraflores))).hasToString(miraflores);
            assertThat(sedes.accesibles()).isEmpty();
        });
    }

    @Test
    void asignacionesInvalidas() {
        EmpresaPrueba e = nuevaEmpresa();
        String principal = principal(e);
        String miraflores = crearSede(e, "MIRAFLORES");
        Usuario u = usuarioCon(e, "Supervisor", "ALMACENES:VER");
        String url = "/api/v1/usuarios/" + u.id() + "/sedes";

        assertThat(put_(url, e.token(), Map.of("sedeIds", List.of(principal), "sedePorDefectoId", miraflores)).estado())
                .isEqualTo(400);
        assertThat(put_(url, e.token(), Map.of("sedeIds", List.of(), "sedePorDefectoId", principal)).estado())
                .isEqualTo(400);
        String inexistente = UUID.randomUUID().toString();
        assertThat(put_(url, e.token(), Map.of("sedeIds", List.of(inexistente), "sedePorDefectoId", inexistente))
                .estado()).isEqualTo(400);
        assertThat(put_("/api/v1/usuarios/" + UUID.randomUUID() + "/sedes", e.token(),
                Map.of("sedeIds", List.of(principal), "sedePorDefectoId", principal)).estado()).isEqualTo(404);
        assertThat(get_(url, u.token()).estado()).as("sin CONFIGURACION:USUARIOS").isEqualTo(403);
        assertThat(get_(url, e.token()).cuerpo().path("sedePorDefectoId").asText()).isEqualTo(principal);
    }

    @Test
    void alMigrarLosUsuariosExistentesQuedanEnTodasLasSedes() {
        EmpresaPrueba e = nuevaEmpresa();
        String principal = principal(e);
        String miraflores = crearSede(e, "MIRAFLORES");
        Usuario u = usuarioCon(e, "Antiguo", "ALMACENES:VER");
        Usuario otro = usuarioCon(e, "Vendedor", "ALMACENES:VER");
        String base = baseDe(e.id());
        sql(base, EsquemaAnterior.SIN_MULTI_SEDE);

        assertThat(migrador.migrar(e.id(), base)).isEqualTo(EsquemaAnterior.ULTIMA);

        JsonNode sedes = get_("/api/v1/usuarios/" + u.id() + "/sedes", e.token()).cuerpo();
        assertThat(ids(sedes.path("sedes"))).containsExactlyInAnyOrder(principal, miraflores);
        assertThat(sedes.path("sedePorDefectoId").asText()).isEqualTo(principal);
        assertThat(ids(get_("/api/v1/usuarios/" + otro.id() + "/sedes", e.token()).cuerpo().path("sedes")))
                .containsExactlyInAnyOrder(principal, miraflores);
        // Dos sedes por tres usuarios (el administrador y dos invitados).
        assertThat(filas(base, "SELECT count(*) AS n FROM usuario_sede").get(0).get("n")).isEqualTo(6L);
        assertThat(filas(base, "SELECT count(*) AS n FROM usuario_sede WHERE por_defecto").get(0).get("n"))
                .as("una sede por defecto por usuario con rol").isEqualTo(
                        filas(base, "SELECT count(DISTINCT usuario_id) AS n FROM usuario_rol").get(0).get("n"));
    }
}
