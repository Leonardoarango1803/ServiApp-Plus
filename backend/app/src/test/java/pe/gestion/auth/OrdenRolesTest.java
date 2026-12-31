package pe.gestion.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.soporte.EsquemaAnterior;
import pe.gestion.soporte.PruebaIntegracion;

/** Cambio inicio-por-rol-y-persona: el orden en que se dieron los roles y el rol principal. */
class OrdenRolesTest extends PruebaIntegracion {

    private static final String ROLES = "/api/v1/roles";
    private static final String USUARIOS = "/api/v1/usuarios";

    @Autowired
    MigradorEmpresas migrador;

    private EmpresaPrueba e;
    private String cajero;
    private String almacenero;

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
        cajero = rol("Cajero", "VENTAS:CREAR");
        almacenero = rol("Almacenero", "INVENTARIO:VER");
    }

    @Test
    void unSegundoRolVaDespuesDelPrincipal() {
        String persona = persona("luis", cajero);
        cambiarRoles(persona, List.of(almacenero, cajero));
        assertThat(roles(persona)).containsExactly("Cajero", "Almacenero");
        assertThat(filas(baseDe(e.id()), "SELECT rol_id, orden FROM usuario_rol WHERE usuario_id = '" + persona
                + "' ORDER BY orden").stream().map(f -> f.get("rol_id").toString()).toList())
                .containsExactly(cajero, almacenero);
    }

    @Test
    void losMismosRolesEnOtroOrdenNoCambianElPrincipal() {
        String persona = persona("ana", cajero);
        cambiarRoles(persona, List.of(cajero, almacenero));
        cambiarRoles(persona, List.of(almacenero, cajero));
        assertThat(roles(persona)).containsExactly("Cajero", "Almacenero");
    }

    @Test
    void alQuitarElPrincipalLoEsElSiguiente() {
        String vendedor = rol("Vendedor", "VENTAS:VER");
        String persona = persona("rosa", cajero);
        cambiarRoles(persona, List.of(cajero, almacenero, vendedor));
        cambiarRoles(persona, List.of(vendedor, almacenero));
        assertThat(roles(persona)).containsExactly("Almacenero", "Vendedor");
        assertThat(filas(baseDe(e.id()), "SELECT orden FROM usuario_rol WHERE usuario_id = '" + persona
                + "' ORDER BY orden").stream().map(f -> f.get("orden")).toList()).containsExactly(1, 2);
    }

    @Test
    void laInvitacionGuardaElOrdenEnviado() {
        Respuesta r = invitarYAceptar(e.token(), Map.of("correo", correo("doble"), "nombre", "Doble",
                "roles", List.of(almacenero, cajero)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(roles(r.texto("id"))).containsExactly("Almacenero", "Cajero");
    }

    @Test
    void elAdministradorVaPrimeroAlActualizarUnaEmpresa() {
        // Roles creados en este orden: Cajero, Almacenero, y después Vendedor.
        String vendedor = rol("Vendedor", "VENTAS:VER");
        String persona = persona("mixta", vendedor);
        cambiarRoles(persona, List.of(vendedor, almacenero, administrador(), cajero));
        String base = baseDe(e.id());
        // La empresa vuelve al esquema anterior al orden y se actualiza.
        sql(base, EsquemaAnterior.HASTA_1_80);
        migrador.migrar(e.id(), base);

        assertThat(filas(base, "SELECT r.nombre FROM usuario_rol ur JOIN rol r ON r.id = ur.rol_id"
                + " WHERE ur.usuario_id = '" + persona + "' ORDER BY ur.orden").stream()
                .map(f -> f.get("nombre").toString()).toList())
                .containsExactly("Administrador", "Cajero", "Almacenero", "Vendedor");
        assertThat(roles(persona)).containsExactly("Administrador", "Cajero", "Almacenero", "Vendedor");
        // Los permisos siguen siendo la suma de todos sus roles: puede ver los roles, que solo da el Administrador.
        String token = tokenEmpresa(correoDe(persona), CLAVE, e.id());
        assertThat(get_(ROLES, token).estado()).isEqualTo(200);
        assertThat(filas(base, "SELECT orden FROM usuario_rol WHERE orden IS NULL")).isEmpty();
    }

    // ---------- Ayudas ----------

    private String rol(String nombre, String... permisos) {
        Respuesta r = post_(ROLES, e.token(), Map.of("nombre", nombre, "permisos", Set.of(permisos)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private String administrador() {
        for (JsonNode r : get_(ROLES, e.token()).cuerpo()) {
            if ("Administrador".equals(r.path("nombre").asText())) return r.path("id").asText();
        }
        throw new IllegalStateException("Sin rol Administrador");
    }

    private static String correo(String prefijo) {
        return prefijo + UUID.randomUUID().toString().substring(0, 8) + "@empresa.test";
    }

    private String persona(String prefijo, String rol) {
        Respuesta r = invitarYAceptar(e.token(), Map.of("correo", correo(prefijo), "nombre", prefijo,
                "roles", List.of(rol)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private void cambiarRoles(String persona, List<String> roles) {
        Respuesta r = put_(USUARIOS + "/" + persona + "/roles", e.token(), Map.of("roles", roles));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(204);
    }

    private JsonNode usuario(String id) {
        for (JsonNode u : get_(USUARIOS, e.token()).cuerpo()) {
            if (id.equals(u.path("id").asText())) return u;
        }
        throw new IllegalStateException("No está el usuario " + id);
    }

    private List<String> roles(String persona) {
        List<String> nombres = new java.util.ArrayList<>();
        usuario(persona).path("roles").forEach(n -> nombres.add(n.asText()));
        return nombres;
    }

    private String correoDe(String persona) {
        return usuario(persona).path("correo").asText();
    }
}
