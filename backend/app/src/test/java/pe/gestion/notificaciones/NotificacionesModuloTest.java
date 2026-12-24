package pe.gestion.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.UsuariosEmpresa;
import pe.gestion.compartido.contexto.ContextoEmpresa;

/** Cambio notificaciones-y-tributos, tareas 1.1 y 1.3: módulo, permisos y destinatarios de la empresa. */
class NotificacionesModuloTest extends PruebaNotificaciones {

    @Autowired
    UsuariosEmpresa usuariosEmpresa;

    @Test
    void empresaNuevaTieneElModuloYSusPermisos() {
        assertThat(modulos()).anyMatch(m -> m.path("codigo").asText().equals("NOTIFICACIONES")
                && m.path("accesible").asBoolean());
        JsonNode admin = lista(exigir(get_("/api/v1/roles", e.token()), 200)).stream()
                .filter(r -> r.path("nombre").asText().equals("Administrador")).findFirst().orElseThrow();
        assertThat(lista(admin.path("permisos"))).extracting(JsonNode::asText)
                .contains("NOTIFICACIONES:VER", "NOTIFICACIONES:TRIBUTOS", "NOTIFICACIONES:GESTIONAR");
    }

    @Test
    void destinatariosConLosPermisosDeSusRoles() {
        usuario("Cajera", Set.of("NOTIFICACIONES:VER", "VENTAS:COBRAR"));
        List<UsuariosEmpresa.Destinatario> activos = ContextoEmpresa.ejecutarComo(e.id(), usuariosEmpresa::activos);
        assertThat(activos).hasSize(2);
        UsuariosEmpresa.Destinatario cajera = activos.stream().filter(d -> d.nombre().equals("Cajera")).findFirst()
                .orElseThrow();
        assertThat(cajera.permisos()).containsExactlyInAnyOrder("NOTIFICACIONES:VER", "VENTAS:COBRAR");
        assertThat(cajera.correo()).startsWith("cajera");
        UsuariosEmpresa.Destinatario admin = activos.stream().filter(d -> d.correo().equals(e.adminCorreo()))
                .findFirst().orElseThrow();
        assertThat(admin.permisos()).contains("NOTIFICACIONES:GESTIONAR", "FINANZAS:VER", "COMPRAS:VER");
    }
}
