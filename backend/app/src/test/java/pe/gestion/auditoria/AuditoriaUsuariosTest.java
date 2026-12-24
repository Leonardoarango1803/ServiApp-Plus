package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * Cambio auditoria-y-observabilidad, tarea 3.1: acciones detalladas de usuarios, invitaciones y roles (módulo
 * {@code auth}).
 */
class AuditoriaUsuariosTest extends PruebaAuditoria {

    private String rol(String nombre, Set<String> permisos) {
        return exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", nombre, "permisos", permisos)), 201)
                .path("id").asText();
    }

    @Test
    void cambioDeRolesDeUnUsuario() {
        String vendedor = rol("Vendedor", Set.of("VENTAS:VER"));
        String cajero = rol("Cajero", Set.of("CAJA:VER"));
        String correo = "roles" + e.ruc() + "@empresa.test";
        String usuario = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Rosa",
                "claveTemporal", CLAVE, "roles", Set.of(vendedor))).texto("id");

        String ruta = "/api/v1/usuarios/" + usuario + "/roles";
        Respuesta r = put_(ruta, e.token(), Map.of("roles", Set.of(vendedor, cajero)));
        assertThat(r.estado()).as(String.valueOf(r.cuerpo())).isLessThan(300);

        Map<String, Object> registro = accion("USUARIOS.ROLES_CAMBIADOS");
        assertThat(registro.get("tipo")).isEqualTo("ACCION");
        assertThat(registro.get("modulo")).isEqualTo("CONFIGURACION");
        assertThat(registro.get("actor")).isEqualTo("USUARIO");
        assertThat(registro.get("usuario_id")).isNotNull();
        assertThat(registro.get("recurso_tipo")).isEqualTo("USUARIO");
        assertThat(registro.get("recurso_id")).isEqualTo(usuario);
        assertThat(registro.get("metodo")).isEqualTo("PUT");
        assertThat(registro.get("ruta")).isEqualTo(ruta);
        assertThat(textos(cambio(registro, "roles").path("antes"))).containsExactly("Vendedor");
        assertThat(textos(cambio(registro, "roles").path("despues"))).containsExactly("Cajero", "Vendedor");
        // Con registro detallado no hay además registro automático de la solicitud.
        assertThat(solicitudes(ruta)).isEmpty();

        // La invitación quedó con los roles con que se invitó.
        Map<String, Object> invitacion = accion("USUARIOS.INVITACION_ENVIADA");
        assertThat(invitacion.get("recurso_id")).isEqualTo(usuario);
        assertThat(textos(cambio(invitacion, "roles").path("despues"))).containsExactly("Vendedor");
        assertThat(detalle(invitacion).path("correo").asText()).isEqualTo(correo);
    }

    @Test
    void rolesInvitacionesMembresiasYSedesQuedanAuditados() {
        // Rol: alta y edición con los permisos antes y después.
        String rol = rol("Almacén", Set.of("INVENTARIO:VER"));
        Map<String, Object> creado = accion("ROLES.ROL_CREADO");
        assertThat(creado.get("recurso_id")).isEqualTo(rol);
        assertThat(textos(cambio(creado, "permisos").path("despues"))).containsExactly("INVENTARIO:VER");
        exigir(put_("/api/v1/roles/" + rol, e.token(), Map.of("nombre", "Almacenero",
                "permisos", Set.of("INVENTARIO:VER", "INVENTARIO:AJUSTAR"))), 200);
        Map<String, Object> editado = accion("ROLES.ROL_EDITADO");
        assertThat(cambio(editado, "nombre").path("antes").asText()).isEqualTo("Almacén");
        assertThat(cambio(editado, "nombre").path("despues").asText()).isEqualTo("Almacenero");
        assertThat(textos(cambio(editado, "permisos").path("antes"))).containsExactly("INVENTARIO:VER");
        assertThat(textos(cambio(editado, "permisos").path("despues")))
                .containsExactly("INVENTARIO:AJUSTAR", "INVENTARIO:VER");
        assertThat(cambio(editado, "descripcion").isMissingNode()).isTrue();

        // Invitación pendiente: reenvío y cancelación.
        String pendiente = exigir(post_("/api/v1/usuarios", e.token(), Map.of("correo",
                "pendiente" + e.ruc() + "@empresa.test", "nombre", "Pedro", "roles", Set.of(rol))), 201)
                .path("id").asText();
        assertThat(post_("/api/v1/usuarios/" + pendiente + "/invitacion", e.token(), null).estado()).isLessThan(300);
        assertThat(delete_("/api/v1/usuarios/" + pendiente + "/invitacion", e.token()).estado()).isLessThan(300);
        assertThat(accion("USUARIOS.INVITACION_REENVIADA").get("recurso_id")).isEqualTo(pendiente);
        Map<String, Object> cancelada = accion("USUARIOS.INVITACION_CANCELADA");
        assertThat(cancelada.get("recurso_id")).isEqualTo(pendiente);
        assertThat(textos(cambio(cancelada, "roles").path("antes"))).containsExactly("Almacenero");
        assertThat(textos(cambio(cancelada, "roles").path("despues"))).isEmpty();

        // Membresía: desactivar y volver a activar.
        String usuario = invitarYAceptar(e.token(), Map.of("correo", "miembro" + e.ruc() + "@empresa.test",
                "nombre", "Mía", "claveTemporal", CLAVE, "roles", Set.of(rol))).texto("id");
        String estado = "/api/v1/usuarios/" + usuario + "/estado";
        assertThat(patch_(estado, e.token(), Map.of("activo", false)).estado()).isLessThan(300);
        assertThat(patch_(estado, e.token(), Map.of("activo", true)).estado()).isLessThan(300);
        Map<String, Object> desactivado = accion("USUARIOS.USUARIO_DESACTIVADO");
        assertThat(desactivado.get("recurso_id")).isEqualTo(usuario);
        assertThat(cambio(desactivado, "activo").path("antes").asBoolean()).isTrue();
        assertThat(cambio(desactivado, "activo").path("despues").asBoolean()).isFalse();
        assertThat(cambio(accion("USUARIOS.USUARIO_ACTIVADO"), "activo").path("despues").asBoolean()).isTrue();
        assertThat(solicitudes(estado)).isEmpty();

        // Sedes del usuario: antes la principal (sin asignación propia), después la nueva.
        planPro();
        String norte = nuevaSede("NORTE", "Norte");
        exigir(put_("/api/v1/usuarios/" + usuario + "/sedes", e.token(), Map.of("sedeIds", List.of(norte),
                "sedePorDefectoId", norte)), 200);
        Map<String, Object> sedes = accion("USUARIOS.SEDES_ASIGNADAS");
        assertThat(sedes.get("recurso_id")).isEqualTo(usuario);
        assertThat(textos(cambio(sedes, "sedes").path("despues"))).containsExactly(norte);
        assertThat(cambio(sedes, "sedePorDefecto").path("despues").asText()).isEqualTo(norte);
    }
}
