package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 5.x: escenarios del spec plataforma/planes-modulos. */
class PlanesModulosTest extends PruebaIntegracion {

    @org.springframework.beans.factory.annotation.Autowired
    pe.gestion.plataforma.modulos.AccesoModulos acceso;

    /** Registra por la plataforma una empresa con el plan indicado, la aprovisiona y devuelve su admin. */
    private EmpresaPrueba empresaConPlan(String plan) {
        String ruc = nuevoRuc();
        String correo = "admin" + ruc + "@empresa.test";
        Respuesta r = post_("/api/v1/plataforma/empresas", tokenOperador(), Map.of(
                "empresa", solicitudRegistro(ruc, "GENERAL", correo), "plan", plan, "prioritaria", false));
        assertThat(r.estado()).isEqualTo(202);
        UUID id = r.id();
        aprovisionador.procesarPendientes();
        return new EmpresaPrueba(id, ruc, correo, tokenEmpresa(correo, CLAVE, id));
    }

    private static String letras() {
        StringBuilder sb = new StringBuilder();
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 0; i < 8; i++) sb.append((char) ('A' + r.nextInt(26)));
        return sb.toString();
    }

    private String token(EmpresaPrueba e) {
        return tokenEmpresa(e.adminCorreo(), CLAVE, e.id());
    }

    private String estadoModulo(String token, String codigo) {
        for (JsonNode m : get_("/api/v1/modulos", token).cuerpo()) {
            if (m.path("codigo").asText().equals(codigo)) return m.path("estado").asText();
        }
        return null;
    }

    @Test
    void altaDeModuloConDependenciaYPlanConLimites() {
        String op = tokenOperador();
        Respuesta m = post_("/api/v1/plataforma/modulos", op, Map.of("codigo", "CAJA_" + letras(),
                "nombre", "Caja", "dependencias", Set.of("VENTAS"), "permisos", Set.of()));
        assertThat(m.estado()).isEqualTo(201);
        Respuesta consulta = get_("/api/v1/plataforma/modulos/" + m.texto("codigo"), op);
        assertThat(consulta.cuerpo().path("dependencias").toString()).contains("VENTAS");

        String codigoPlan = "BAS" + (System.nanoTime() % 100000);
        Respuesta p = post_("/api/v1/plataforma/planes", op, Map.of("codigo", codigoPlan, "nombre", "Básico 2",
                "precio", 49.90, "modulos", Set.of("INVENTARIO", "VENTAS"), "limites", Map.of("USUARIOS", 3)));
        assertThat(p.estado()).isEqualTo(201);
        assertThat(p.cuerpo().path("modulos").toString()).contains("INVENTARIO", "VENTAS", "CONFIGURACION");
        assertThat(p.cuerpo().path("limites").path("USUARIOS").asInt()).isEqualTo(3);

        // Un plan no puede incluir un módulo sin sus dependencias.
        assertThat(post_("/api/v1/plataforma/planes", op, Map.of("codigo", codigoPlan + "X", "nombre", "Malo",
                "precio", 1, "modulos", Set.of("VENTAS"))).codigo()).isEqualTo("DEPENDENCIA_FALTANTE");
    }

    @Test
    void moduloAdicionalYSincronizacionAlContratarYRetirar() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        String op = tokenOperador();
        assertThat(get_("/api/v1/personal/puestos", e.token()).estado()).isEqualTo(403);

        Respuesta personal = post_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", op, Map.of("modulo", "PERSONAL"));
        assertThat(personal.estado()).isEqualTo(201);
        assertThat(personal.texto("origen")).isEqualTo("ADICIONAL");

        Respuesta almacenes = post_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", op, Map.of("modulo", "ALMACENES"));
        assertThat(almacenes.estado()).isEqualTo(201);
        String t = token(e);
        assertThat(estadoModulo(t, "ALMACENES")).isEqualTo("ACTIVO");
        assertThat(estadoModulo(t, "PERSONAL")).isEqualTo("ACTIVO");
        assertThat(post_("/api/v1/almacenes", t, Map.of("codigo", "ALM-9", "nombre", "Depósito", "tipo", "SECUNDARIO"))
                .estado()).isEqualTo(201);

        assertThat(delete_("/api/v1/plataforma/empresas/" + e.id() + "/modulos/ALMACENES", op).estado()).isEqualTo(204);
        assertThat(estadoModulo(t, "ALMACENES")).isEqualTo("INACTIVO");
        Respuesta bloqueado = get_("/api/v1/almacenes", t);
        assertThat(bloqueado.estado()).isEqualTo(403);
        assertThat(bloqueado.texto("modulo")).isEqualTo("ALMACENES");
        // Los datos se conservan: al volver a contratar, el almacén sigue allí.
        post_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", op, Map.of("modulo", "ALMACENES"));
        assertThat(get_("/api/v1/almacenes", token(e)).cuerpo().findValuesAsText("codigo")).contains("ALM-9");
    }

    @Test
    void dependenciaFaltanteAlContratar() {
        String op = tokenOperador();
        String plan = "SOLO" + (System.nanoTime() % 100000);
        post_("/api/v1/plataforma/planes", op, Map.of("codigo", plan, "nombre", "Solo configuración", "precio", 0,
                "modulos", Set.of()));
        EmpresaPrueba e = empresaConPlan(plan);
        Respuesta r = post_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", op, Map.of("modulo", "VENTAS"));
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("DEPENDENCIA_FALTANTE");
        assertThat(r.cuerpo().path("faltantes").toString()).contains("INVENTARIO");
    }

    @Test
    void desactivarModuloContratadoLoQuitaDelMenuYDeniegaElAcceso() {
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(get_("/api/v1/modulos/disponibles", e.token()).cuerpo().findValuesAsText("codigo")).contains("VENTAS");
        Respuesta r = patch_("/api/v1/modulos/VENTAS", e.token(), Map.of("activo", false));
        assertThat(r.estado()).isEqualTo(200);
        assertThat(r.texto("estado")).isEqualTo("INACTIVO");
        assertThat(get_("/api/v1/modulos/disponibles", e.token()).cuerpo().findValuesAsText("codigo"))
                .doesNotContain("VENTAS");
        Respuesta venta = get_("/api/v1/clientes", e.token());
        assertThat(venta.estado()).isEqualTo(403);
        assertThat(venta.codigo()).isEqualTo("MODULO_SIN_ACCESO");
        assertThat(venta.texto("modulo")).isEqualTo("VENTAS");

        // El módulo base no se puede desactivar.
        assertThat(patch_("/api/v1/modulos/CONFIGURACION", e.token(), Map.of("activo", false)).estado()).isEqualTo(409);
    }

    @Test
    void activarModuloNoContratadoNoDaAccesoYRegistraInconsistencia() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        assertThat(patch_("/api/v1/modulos/PERSONAL", e.token(), Map.of("activo", true)).codigo())
                .isEqualTo("MODULO_NO_CONTRATADO");
        sql(baseDe(e.id()), "INSERT INTO modulo_empresa (codigo, estado, contratado) VALUES ('PERSONAL', 'ACTIVO', true)");
        acceso.invalidar(e.id());
        Respuesta r = get_("/api/v1/personal/puestos", e.token());
        assertThat(r.estado()).isEqualTo(403);
        JsonNode inconsistencias = get_("/api/v1/plataforma/empresas/" + e.id() + "/inconsistencias", tokenOperador()).cuerpo();
        assertThat(inconsistencias.findValuesAsText("modulo")).contains("PERSONAL");
    }

    @Test
    void contratacionVencidaDeniegaElAcceso() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        String op = tokenOperador();
        post_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", op, Map.of("modulo", "PERSONAL"));
        String t = token(e);
        assertThat(get_("/api/v1/personal/puestos", t).estado()).isEqualTo(200);
        LocalDate ayer = LocalDate.now().minusDays(1);
        assertThat(put_("/api/v1/plataforma/empresas/" + e.id() + "/modulos/PERSONAL", op,
                Map.of("inicio", ayer.minusDays(30).toString(), "fin", ayer.toString())).estado()).isEqualTo(200);
        assertThat(get_("/api/v1/personal/puestos", t).estado()).isEqualTo(403);
    }

    @Test
    void menuFiltradoPorPermisosDelUsuario() {
        EmpresaPrueba e = nuevaEmpresa();
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Vendedor",
                "permisos", Set.of("VENTAS:VER", "VENTAS:CREAR"))).texto("id");
        String correo = "vendedor" + e.ruc() + "@empresa.test";
        invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Vendedor", "claveTemporal", CLAVE,
                "roles", Set.of(rol)));
        List<String> menu = get_("/api/v1/modulos/disponibles", tokenEmpresa(correo, CLAVE, e.id())).cuerpo()
                .findValuesAsText("codigo");
        assertThat(menu).containsExactly("VENTAS");
    }

    @Test
    void limiteDeUsuariosDelPlan() {
        EmpresaPrueba e = nuevaEmpresa(); // plan de prueba: 3 usuarios
        String rol = get_("/api/v1/roles", e.token()).cuerpo().get(0).path("id").asText();
        for (int i = 2; i <= 3; i++) {
            assertThat(invitarYAceptar(e.token(), Map.of("correo", "u" + i + e.ruc() + "@empresa.test",
                    "nombre", "Usuario " + i, "claveTemporal", CLAVE, "roles", Set.of(rol))).estado()).isEqualTo(201);
        }
        Respuesta cuarto = invitarYAceptar(e.token(), Map.of("correo", "u4" + e.ruc() + "@empresa.test",
                "nombre", "Usuario 4", "claveTemporal", CLAVE, "roles", Set.of(rol)));
        assertThat(cuarto.estado()).isEqualTo(422);
        assertThat(cuarto.codigo()).isEqualTo("LIMITE_PLAN");
    }
}
