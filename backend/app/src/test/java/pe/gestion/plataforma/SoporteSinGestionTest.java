package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Cambio corregir-hallazgos-medios-seguridad, tarea 3.2: el token de soporte no gestiona usuarios ni exporta. */
class SoporteSinGestionTest extends PruebaBackoffice {

    private Respuesta abrir(OperadorPrueba op, EmpresaPrueba e, String modo) {
        return post_("/api/v1/plataforma/empresas/" + e.id() + "/soporte", op.token(),
                Map.of("motivo", "Revisar configuración", "minutos", 30, "modo", modo));
    }

    @Test
    void accesoCompletoNoGestionaUsuariosNiRoles() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(put_("/api/v1/parametros/SOPORTE_ESCRITURA", e.token(), Map.of("valor", "true")).estado())
                .isEqualTo(200);
        Respuesta a = abrir(op, e, "COMPLETO");
        assertThat(a.estado()).as(a.cuerpo().toString()).isEqualTo(201);
        String token = a.texto("token");
        UUID acceso = UUID.fromString(a.cuerpo().path("acceso").path("id").asText());
        String correo = "soporte" + e.ruc() + "@externo.test";

        // Invitar un usuario con el rol Administrador.
        UUID rolAdmin = UUID.fromString(get_("/api/v1/roles", e.token()).cuerpo().findParents("nombre").stream()
                .filter(r -> r.path("nombre").asText().equals("Administrador")).findFirst().orElseThrow()
                .path("id").asText());
        Respuesta invitar = post_("/api/v1/usuarios", token, Map.of("correo", correo, "nombre", "Cuenta propia",
                "roles", Set.of(rolAdmin)));
        assertThat(invitar.estado()).isEqualTo(403);
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.usuario WHERE correo = '" + correo + "'")).isEmpty();

        // Crear un rol o cambiar los roles de un usuario.
        assertThat(post_("/api/v1/roles", token, Map.of("nombre", "Soporte total",
                "permisos", Set.of("CONFIGURACION:USUARIOS"))).estado()).isEqualTo(403);
        UUID admin = UUID.fromString(filas(CONTROL, "SELECT id FROM auth.usuario WHERE correo = '" + e.adminCorreo()
                + "'").get(0).get("id").toString());
        assertThat(put_("/api/v1/usuarios/" + admin + "/roles", token, Map.of("roles", rolMinimo(e.token())))
                .estado()).isEqualTo(403);
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM rol WHERE nombre = 'Soporte total'")).isEmpty();

        // Los intentos quedan en el registro del acceso.
        assertThat(get_("/api/v1/soporte/accesos/" + acceso, e.token()).cuerpo().path("registro")
                .findValuesAsText("ruta")).contains("/api/v1/usuarios", "/api/v1/roles");
    }

    @Test
    void ningunAccesoDeSoporteExportaLosDatos() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        String lectura = abrir(op, e, "LECTURA").texto("token");
        assertThat(post_("/api/v1/exportaciones-datos", lectura, null).estado()).isEqualTo(403);
        assertThat(get_("/api/v1/exportaciones-datos", lectura).estado()).isEqualTo(403);
        assertThat(get_("/api/v1/exportaciones-datos/" + UUID.randomUUID() + "/archivo", lectura).estado())
                .isEqualTo(403);
        post_("/api/v1/plataforma/soporte/accesos/actual/cierre", op.token(), null);

        assertThat(put_("/api/v1/parametros/SOPORTE_ESCRITURA", e.token(), Map.of("valor", "true")).estado())
                .isEqualTo(200);
        OperadorPrueba otro = operador("SOPORTE");
        String completo = abrir(otro, e, "COMPLETO").texto("token");
        assertThat(post_("/api/v1/exportaciones-datos", completo, null).estado()).isEqualTo(403);
        // La empresa sí puede exportar.
        assertThat(post_("/api/v1/exportaciones-datos", e.token(), null).estado()).isIn(201, 202);
    }
}
