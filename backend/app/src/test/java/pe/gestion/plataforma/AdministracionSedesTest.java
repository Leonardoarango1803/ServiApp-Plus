package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Edición, sede principal, desactivación y reactivación de sedes (spec plataforma/sedes). */
class AdministracionSedesTest extends PruebaIntegracion {

    private static final String TW = "/api/v1/tienda-web";

    private String crearSede(EmpresaPrueba e, String codigo) {
        Respuesta r = post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", "Sede " + codigo));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private JsonNode sede(EmpresaPrueba e, String id) {
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("id").asText().equals(id)) return s;
        }
        throw new AssertionError("Sede no encontrada " + id);
    }

    private String principal(EmpresaPrueba e) {
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) return s.path("id").asText();
        }
        throw new AssertionError("Sin sede principal");
    }

    private Respuesta estado(EmpresaPrueba e, String sedeId, boolean activo) {
        return patch_("/api/v1/sedes/" + sedeId + "/estado", e.token(), Map.of("activo", activo));
    }

    private String almacen(EmpresaPrueba e, String codigo, String sedeId) {
        Respuesta r = post_("/api/v1/almacenes", e.token(), Map.of("codigo", codigo, "nombre", "Almacén " + codigo,
                "tipo", "TIENDA", "sedeId", sedeId));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private static List<String> motivos(Respuesta r) {
        List<String> m = new ArrayList<>();
        r.cuerpo().path("motivos").forEach(n -> m.add(n.asText()));
        return m;
    }

    @Test
    void edicionYCambioDeSedePrincipal() {
        EmpresaPrueba e = nuevaEmpresa();
        String centro = principal(e);
        String miraflores = crearSede(e, "MIRAFLORES");

        Respuesta editada = put_("/api/v1/sedes/" + miraflores, e.token(), Map.of("nombre", "Miraflores",
                "direccion", "Av. Larco 345", "telefono", "014441234"));
        assertThat(editada.estado()).as(editada.cuerpo().toString()).isEqualTo(200);
        assertThat(editada.texto("direccion")).isEqualTo("Av. Larco 345");
        assertThat(editada.texto("codigo")).isEqualTo("MIRAFLORES");
        assertThat(editada.cuerpo().path("principal").asBoolean()).isFalse();
        assertThat(put_("/api/v1/sedes/" + miraflores, e.token(), Map.of("direccion", "x")).estado()).isEqualTo(400);

        Respuesta nueva = put_("/api/v1/sedes/" + miraflores, e.token(), Map.of("nombre", "Miraflores",
                "direccion", "Av. Larco 345", "principal", true));
        assertThat(nueva.cuerpo().path("principal").asBoolean()).isTrue();
        assertThat(principal(e)).isEqualTo(miraflores);
        assertThat(sede(e, centro).path("principal").asBoolean()).isFalse();

        // Una sede inactiva no puede ser la principal.
        String surco = crearSede(e, "SURCO");
        assertThat(estado(e, surco, false).estado()).isEqualTo(200);
        Respuesta inactiva = put_("/api/v1/sedes/" + surco, e.token(), Map.of("nombre", "Surco", "principal", true));
        assertThat(inactiva.estado()).isEqualTo(409);
        assertThat(inactiva.codigo()).isEqualTo("SEDE_INACTIVA");
        assertThat(principal(e)).isEqualTo(miraflores);

        // La principal no se desactiva.
        Respuesta laPrincipal = estado(e, miraflores, false);
        assertThat(laPrincipal.estado()).isEqualTo(409);
        assertThat(laPrincipal.codigo()).isEqualTo("SEDE_CON_PENDIENTES");
        assertThat(motivos(laPrincipal)).containsExactly("PRINCIPAL");
        assertThat(put_("/api/v1/sedes/" + miraflores, cajero(e), Map.of("nombre", "X")).estado()).isEqualTo(403);
    }

    private String cajero(EmpresaPrueba e) {
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol cajero",
                "permisos", Set.of("CAJA:VER", "CAJA:OPERAR"))).texto("id");
        String correo = "cajero" + e.ruc() + "@empresa.test";
        Respuesta u = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Cajero",
                "claveTemporal", CLAVE, "roles", Set.of(rol)));
        assertThat(u.estado()).as(u.cuerpo().toString()).isEqualTo(201);
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    @Test
    void sedeConCajaAbiertaYStockNoSeDesactiva() {
        EmpresaPrueba e = nuevaEmpresa();
        String miraflores = crearSede(e, "MIRAFLORES");
        String alm = almacen(e, "ALM-MIR", miraflores);
        String producto = post_("/api/v1/productos", e.token(), Map.of("codigo", "P-1", "nombre", "Producto",
                "unidad", "UND", "costo", 1, "precio", 2)).texto("id");
        assertThat(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", alm, "motivo",
                "INVENTARIO_INICIAL", "lineas", List.of(Map.of("productoId", producto, "cantidad", 4,
                        "costoUnitario", 1)))).estado()).isEqualTo(201);
        String caja = post_("/api/v1/cajas", e.token(), Map.of("sedeId", miraflores, "codigo", "C-MIR",
                "nombre", "Caja Miraflores")).texto("id");
        Respuesta sesion = post_("/api/v1/cajas/sesiones", e.token(), Map.of("cajaId", caja, "fondoInicial", 50));
        assertThat(sesion.estado()).as(sesion.cuerpo().toString()).isEqualTo(201);

        Respuesta r = estado(e, miraflores, false);
        assertThat(r.estado()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("SEDE_CON_PENDIENTES");
        assertThat(motivos(r)).containsExactlyInAnyOrder("CAJA_ABIERTA", "STOCK");
        assertThat(sede(e, miraflores).path("activo").asBoolean()).isTrue();
    }

    @Test
    void cierreDeUnLocal() {
        EmpresaPrueba e = nuevaEmpresa();
        String centro = principal(e);
        String miraflores = crearSede(e, "MIRAFLORES");
        String surco = crearSede(e, "SURCO");
        String alm = almacen(e, "ALM-MIR", miraflores);
        assertThat(put_(TW + "/recojos/" + miraflores, e.token(), Map.of("almacenId", alm)).estado()).isEqualTo(200);
        Respuesta zona = post_(TW + "/zonas", e.token(), Map.of("nombre", "Miraflores", "costoEnvio", 8,
                "sedeId", miraflores, "almacenId", alm));
        assertThat(zona.estado()).as(zona.cuerpo().toString()).isEqualTo(201);

        // Un cajero solo de Miraflores y un supervisor de Miraflores (por defecto) y Surco.
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol caja",
                "permisos", Set.of("CAJA:VER"))).texto("id");
        String cajero = usuario(e, "Cajero", rol);
        String supervisor = usuario(e, "Supervisor", rol);
        assertThat(put_("/api/v1/usuarios/" + cajero + "/sedes", e.token(), Map.of("sedeIds", List.of(miraflores),
                "sedePorDefectoId", miraflores)).estado()).isEqualTo(200);
        assertThat(put_("/api/v1/usuarios/" + supervisor + "/sedes", e.token(), Map.of("sedeIds",
                List.of(miraflores, surco), "sedePorDefectoId", miraflores)).estado()).isEqualTo(200);

        Respuesta r = estado(e, miraflores, false);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.cuerpo().path("activo").asBoolean()).isFalse();

        String base = baseDe(e.id());
        assertThat(filas(base, "SELECT activo FROM almacen WHERE id = '" + alm + "'").get(0).get("activo"))
                .isEqualTo(false);
        assertThat(filas(base, "SELECT count(*) AS n FROM tienda_web_recojo WHERE sede_id = '" + miraflores + "'")
                .get(0).get("n")).isEqualTo(0L);
        assertThat(filas(base, "SELECT activo FROM tienda_web_zona WHERE id = '" + zona.texto("id") + "'")
                .get(0).get("activo")).isEqualTo(false);

        JsonNode delCajero = get_("/api/v1/usuarios/" + cajero + "/sedes", e.token()).cuerpo();
        assertThat(delCajero.path("sedePorDefectoId").asText()).isEqualTo(centro);
        assertThat(delCajero.path("sedes")).hasSize(1);
        JsonNode delSupervisor = get_("/api/v1/usuarios/" + supervisor + "/sedes", e.token()).cuerpo();
        assertThat(delSupervisor.path("sedePorDefectoId").asText()).isEqualTo(surco);
        assertThat(delSupervisor.path("sedes")).hasSize(1);
        assertThat(filas(base, "SELECT count(*) AS n FROM usuario_sede WHERE sede_id = '" + miraflores + "'")
                .get(0).get("n")).isEqualTo(0L);
    }

    private String usuario(EmpresaPrueba e, String nombre, String rol) {
        Respuesta u = invitarYAceptar(e.token(), Map.of("correo", nombre.toLowerCase() + e.ruc()
                + "@empresa.test", "nombre", nombre, "claveTemporal", CLAVE, "roles", Set.of(rol)));
        assertThat(u.estado()).as(u.cuerpo().toString()).isEqualTo(201);
        return u.texto("id");
    }

    @Test
    void reactivacionDentroDelLimiteDelPlan() {
        EmpresaPrueba e = nuevaEmpresa();
        // El plan de prueba admite 3 sedes activas: la principal y dos más.
        String norte = crearSede(e, "NORTE");
        String alm = almacen(e, "ALM-NOR", norte);
        crearSede(e, "SUR");
        assertThat(estado(e, norte, false).estado()).isEqualTo(200);
        String este = crearSede(e, "ESTE");

        Respuesta sinCupo = estado(e, norte, true);
        assertThat(sinCupo.estado()).isEqualTo(422);
        assertThat(sinCupo.codigo()).isEqualTo("LIMITE_PLAN");
        assertThat(sede(e, norte).path("activo").asBoolean()).isFalse();

        assertThat(estado(e, este, false).estado()).isEqualTo(200);
        Respuesta reabierta = estado(e, norte, true);
        assertThat(reabierta.estado()).as(reabierta.cuerpo().toString()).isEqualTo(200);
        assertThat(reabierta.cuerpo().path("activo").asBoolean()).isTrue();
        String base = baseDe(e.id());
        assertThat(filas(base, "SELECT activo FROM almacen WHERE id = '" + alm + "'").get(0).get("activo"))
                .as("sus almacenes siguen inactivos").isEqualTo(false);
        assertThat(filas(base, "SELECT count(*) AS n FROM usuario_sede WHERE sede_id = '" + norte + "'")
                .get(0).get("n")).isEqualTo(0L);
    }
}
