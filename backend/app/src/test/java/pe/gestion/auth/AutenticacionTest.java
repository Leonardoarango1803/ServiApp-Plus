package pe.gestion.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.auth.seguridad.LimitadorSolicitudesIp;
import pe.gestion.auth.seguridad.PropiedadesSeguridad;
import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 2.1 y 4.x: escenarios del spec plataforma/autenticacion y formato de errores. */
class AutenticacionTest extends PruebaIntegracion {

    @Test
    void credencialesValidasDevuelvenTokensYEmpresas() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta r = login(e.adminCorreo(), CLAVE);
        assertThat(r.estado()).isEqualTo(200);
        assertThat(r.texto("tokenAcceso")).isNotBlank();
        assertThat(r.texto("tokenRenovacion")).isNotBlank();
        assertThat(r.cuerpo().path("empresas").findValuesAsText("id")).contains(e.id().toString());
    }

    @Test
    void credencialesInvalidasConMensajeGenerico() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta claveMala = login(e.adminCorreo(), "otraClave123");
        Respuesta correoInexistente = login("nadie" + UUID.randomUUID() + "@empresa.test", "otraClave123");
        assertThat(claveMala.estado()).isEqualTo(401);
        assertThat(correoInexistente.estado()).isEqualTo(401);
        assertThat(claveMala.texto("detail")).isEqualTo(correoInexistente.texto("detail"));
    }

    @Test
    void usuarioConDosEmpresasYEmpresaAjena() {
        EmpresaPrueba a = nuevaEmpresa();
        EmpresaPrueba b = nuevaEmpresa();
        EmpresaPrueba c = nuevaEmpresa();
        String rolAdminB = get_("/api/v1/roles", b.token()).cuerpo().get(0).path("id").asText();
        // El administrador de A también pertenece a B.
        assertThat(invitarYAceptar(b.token(), Map.of("correo", a.adminCorreo(), "nombre", "Admin A",
                "roles", Set.of(rolAdminB))).estado()).isEqualTo(201);
        post_("/api/v1/sedes", b.token(), Map.of("codigo", "SEDE-B", "nombre", "Solo en B"));

        String tokenB = tokenEmpresa(a.adminCorreo(), CLAVE, b.id());
        assertThat(get_("/api/v1/auth/sesiones/actual", tokenB).texto("empresaId")).isEqualTo(b.id().toString());
        assertThat(get_("/api/v1/sedes", tokenB).cuerpo().findValuesAsText("codigo")).contains("SEDE-B");

        String acceso = login(a.adminCorreo(), CLAVE).texto("tokenAcceso");
        Respuesta ajena = put_("/api/v1/auth/sesiones/actual/empresa", acceso, Map.of("empresaId", c.id()));
        assertThat(ajena.estado()).isEqualTo(403);
        assertThat(ajena.codigo()).isEqualTo("EMPRESA_AJENA");
    }

    @Test
    void renovacionReutilizadaInvalidaLaFamiliaYCierreDeSesion() {
        EmpresaPrueba e = nuevaEmpresa();
        String renovacion = login(e.adminCorreo(), CLAVE).texto("tokenRenovacion");
        Respuesta primera = post_("/api/v1/auth/sesiones/renovacion", null, Map.of("tokenRenovacion", renovacion));
        assertThat(primera.estado()).isEqualTo(200);
        String derivado = primera.texto("tokenRenovacion");

        Respuesta reutilizada = post_("/api/v1/auth/sesiones/renovacion", null, Map.of("tokenRenovacion", renovacion));
        assertThat(reutilizada.estado()).isEqualTo(401);
        assertThat(reutilizada.codigo()).isEqualTo("TOKEN_REUTILIZADO");
        assertThat(post_("/api/v1/auth/sesiones/renovacion", null, Map.of("tokenRenovacion", derivado)).estado()).isEqualTo(401);

        String otra = login(e.adminCorreo(), CLAVE).texto("tokenRenovacion");
        assertThat(post_("/api/v1/auth/sesiones/cierre", null, Map.of("tokenRenovacion", otra)).estado()).isEqualTo(204);
        assertThat(post_("/api/v1/auth/sesiones/renovacion", null, Map.of("tokenRenovacion", otra)).estado()).isEqualTo(401);
    }

    @Test
    void bloqueoTemporalTrasCincoIntentosFallidos() {
        EmpresaPrueba e = nuevaEmpresa();
        for (int i = 0; i < 5; i++) {
            assertThat(login(e.adminCorreo(), "incorrecta" + i).estado()).isEqualTo(401);
        }
        // Bloqueada, rechaza aun la clave correcta, con la misma respuesta que un correo sin cuenta.
        Respuesta bloqueada = login(e.adminCorreo(), CLAVE);
        assertThat(bloqueada.estado()).isEqualTo(401);
        Respuesta sinCuenta = null;
        for (int i = 0; i < 6; i++) {
            sinCuenta = login("nadie-" + UUID.randomUUID() + "@ejemplo.pe", "incorrecta" + i);
            assertThat(sinCuenta.estado()).isEqualTo(401);
        }
        Respuesta sextoBloqueado = login(e.adminCorreo(), "incorrecta6");
        assertThat(sextoBloqueado.estado()).isEqualTo(401);
        assertThat(sextoBloqueado.codigo()).isEqualTo(sinCuenta.codigo());
        assertThat(sextoBloqueado.texto("detail")).isEqualTo(sinCuenta.texto("detail")).isEqualTo("Credenciales inválidas");
    }

    @Test
    void limitadorPorIp() {
        LimitadorSolicitudesIp limitador = new LimitadorSolicitudesIp(
                new PropiedadesSeguridad.Auth(5, Duration.ofMinutes(15), 3), new ObjectMapper());
        assertThat(limitador.permitir("10.0.0.1")).isTrue();
        assertThat(limitador.permitir("10.0.0.1")).isTrue();
        assertThat(limitador.permitir("10.0.0.1")).isTrue();
        assertThat(limitador.permitir("10.0.0.1")).isFalse();
        assertThat(limitador.permitir("10.0.0.2")).isTrue();
    }

    @Test
    void permisoFaltanteYRolAdministradorInicial() {
        EmpresaPrueba e = nuevaEmpresa();
        List<String> permisosAdmin = mapper.convertValue(get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos"),
                mapper.getTypeFactory().constructCollectionType(List.class, String.class));
        assertThat(permisosAdmin).contains("CONFIGURACION:USUARIOS", "INVENTARIO:AJUSTAR", "ALMACENES:EDITAR",
                "VENTAS:ANULAR", "PERSONAL:HORARIOS");

        String rolCajero = post_("/api/v1/roles", e.token(), Map.of("nombre", "Cajero",
                "permisos", Set.of("VENTAS:VER", "VENTAS:CREAR", "INVENTARIO:VER"))).texto("id");
        String correo = "cajero" + e.ruc() + "@empresa.test";
        invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Cajero", "claveTemporal", CLAVE,
                "roles", Set.of(rolCajero)));
        String tokenCajero = tokenEmpresa(correo, CLAVE, e.id());
        String tienda = get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
        Respuesta r = post_("/api/v1/inventario/ajustes", tokenCajero, Map.of("almacenId", tienda, "motivo", "CONTEO",
                "conteos", List.of(Map.of("productoId", UUID.randomUUID(), "cantidadContada", 1))));
        assertThat(r.estado()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("PERMISO_DENEGADO");
    }

    @Test
    void usuarioDesactivadoEnUnaEmpresaSigueEnLaOtra() {
        EmpresaPrueba a = nuevaEmpresa();
        EmpresaPrueba b = nuevaEmpresa();
        String correo = "compartido" + a.ruc() + "@empresa.test";
        String rolA = get_("/api/v1/roles", a.token()).cuerpo().get(0).path("id").asText();
        String rolB = get_("/api/v1/roles", b.token()).cuerpo().get(0).path("id").asText();
        String usuario = invitarYAceptar(a.token(), Map.of("correo", correo, "nombre", "Compartido",
                "claveTemporal", CLAVE, "roles", Set.of(rolA))).texto("id");
        invitarYAceptar(b.token(), Map.of("correo", correo, "nombre", "Compartido", "roles", Set.of(rolB)));

        assertThat(patch_("/api/v1/usuarios/" + usuario + "/estado", a.token(), Map.of("activo", false)).estado())
                .isBetween(200, 204);
        String acceso = login(correo, CLAVE).texto("tokenAcceso");
        assertThat(put_("/api/v1/auth/sesiones/actual/empresa", acceso, Map.of("empresaId", a.id())).estado()).isEqualTo(403);
        assertThat(put_("/api/v1/auth/sesiones/actual/empresa", acceso, Map.of("empresaId", b.id())).estado()).isEqualTo(200);
    }

    @Test
    void erroresConFormatoProblemDetail() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta noEncontrado = get_("/api/v1/productos/" + UUID.randomUUID(), e.token());
        assertThat(noEncontrado.estado()).isEqualTo(404);
        assertThat(noEncontrado.cuerpo().has("title")).isTrue();
        assertThat(noEncontrado.cuerpo().has("status")).isTrue();
        assertThat(noEncontrado.codigo()).isEqualTo("NO_ENCONTRADO");

        Respuesta invalido = post_("/api/v1/productos", e.token(), Map.of("nombre", "Sin código"));
        assertThat(invalido.estado()).as(invalido.cuerpo().toString()).isEqualTo(400);
        JsonNode errores = invalido.cuerpo().path("errores");
        assertThat(errores.findValuesAsText("campo")).as(invalido.cuerpo().toString()).contains("codigo", "unidad");

        assertThat(get_("/api/v1/productos", null).estado()).isEqualTo(401);
    }

    @Test
    void endpointsDeAutenticacionDocumentadosEnOpenApi() {
        Respuesta docs = get_("/v3/api-docs", null);
        assertThat(docs.estado()).isEqualTo(200);
        JsonNode paths = docs.cuerpo().path("paths");
        assertThat(paths.has("/api/v1/auth/sesiones")).isTrue();
        assertThat(paths.has("/api/v1/auth/sesiones/renovacion")).isTrue();
        assertThat(paths.has("/api/v1/auth/sesiones/actual/empresa")).isTrue();
        assertThat(paths.has("/api/v1/inventario/ingresos/csv")).isTrue();
        assertThat(get_("/swagger-ui/index.html", null).estado()).isEqualTo(200);
    }
}
