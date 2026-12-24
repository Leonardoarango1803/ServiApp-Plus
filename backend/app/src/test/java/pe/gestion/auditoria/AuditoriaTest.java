package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.micrometer.core.instrument.MeterRegistry;
import pe.gestion.tiendaweb.PruebaTiendaWeb;

/**
 * Cambio auditoria-y-observabilidad, grupo 2: registro automático de escrituras, rechazos por permisos, inicio de
 * sesión, falla del registro sin falla de la operación y protección de la tabla en la base.
 */
class AuditoriaTest extends PruebaTiendaWeb {

    @Autowired
    MeterRegistry metricas;

    private List<Map<String, Object>> registros(String condicion) {
        return filas(baseDe(e.id()), "SELECT * FROM auditoria WHERE " + condicion + " ORDER BY fecha");
    }

    @Test
    void escrituraExitosaQuedaRegistrada() {
        long antes = registros("ruta = '/api/v1/productos' AND metodo = 'POST'").size();
        Respuesta p = post_("/api/v1/productos", e.token(), Map.of("codigo", "AUD-1", "nombre", "Azúcar",
                "unidad", "UND", "costo", 3, "precio", 5));
        assertThat(p.estado()).as(p.cuerpo().toString()).isEqualTo(201);

        List<Map<String, Object>> r = registros("ruta = '/api/v1/productos' AND metodo = 'POST'");
        assertThat(r).hasSize((int) antes + 1);
        Map<String, Object> ultimo = r.get(r.size() - 1);
        assertThat(ultimo.get("tipo")).isEqualTo("SOLICITUD");
        assertThat(ultimo.get("actor")).isEqualTo("USUARIO");
        assertThat(ultimo.get("usuario_id")).isNotNull();
        assertThat(ultimo.get("estado_http")).isEqualTo(201);
        assertThat(ultimo.get("recurso_tipo")).isEqualTo("productos");
        assertThat(ultimo.get("ip")).isNotNull();
        assertThat(ultimo.get("fecha")).isNotNull();
    }

    @Test
    void rechazoPorPermisosQuedaRegistrado() {
        String vendedor = usuario("Vendedor", Set.of("VENTAS:VER"));
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Otro", "permisos", Set.of("VENTAS:VER")))
                .texto("id");
        Respuesta r = put_("/api/v1/roles/" + rol, vendedor, Map.of("nombre", "Otro", "permisos", Set.of()));
        assertThat(r.estado()).isEqualTo(403);

        List<Map<String, Object>> reg = registros("ruta = '/api/v1/roles/" + rol + "' AND estado_http = 403");
        assertThat(reg).hasSize(1);
        assertThat(reg.get(0).get("recurso_id")).isEqualTo(rol);
        assertThat(reg.get(0).get("metodo")).isEqualTo("PUT");
    }

    @Test
    void errorDeValidacionNoSeRegistra() {
        Respuesta r = post_("/api/v1/productos", e.token(), Map.of("codigo", "AUD-2", "nombre", "Malo",
                "unidad", "NO_EXISTE", "costo", 3, "precio", 5));
        assertThat(r.estado()).isBetween(400, 422).isNotEqualTo(403);
        assertThat(registros("estado_http = " + r.estado())).isEmpty();
    }

    @Test
    void pedidoDeLaTiendaWebNoSeRegistra() {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);
        long antes = registros("TRUE").size();
        registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));
        assertThat(registros("TRUE")).hasSize((int) antes);
    }

    @Test
    void lecturaNoSeRegistra() {
        long antes = registros("TRUE").size();
        assertThat(get_("/api/v1/productos", e.token()).estado()).isEqualTo(200);
        assertThat(registros("TRUE")).hasSize((int) antes);
    }

    @Test
    void inicioDeSesionSeRegistraYLaRenovacionNo() {
        String correo = "sesion" + e.ruc() + "@empresa.test";
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Consulta", "permisos", Set.of("VENTAS:VER")))
                .texto("id");
        Respuesta inv = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Sesión",
                "claveTemporal", CLAVE, "roles", Set.of(rol)));
        assertThat(inv.estado()).isEqualTo(201);
        String usuarioId = inv.texto("id");

        String acceso = login(correo, CLAVE).texto("tokenAcceso");
        Respuesta sel = put_("/api/v1/auth/sesiones/actual/empresa", acceso, Map.of("empresaId", e.id()));
        assertThat(sel.estado()).isEqualTo(200);
        String condicion = "accion = 'SESION.INICIADA' AND usuario_id = '" + usuarioId + "'";
        List<Map<String, Object>> r = registros(condicion);
        assertThat(r).hasSize(1);
        assertThat(r.get(0).get("ip")).isNotNull();

        Respuesta renovada = post_("/api/v1/auth/sesiones/renovacion", null,
                Map.of("tokenRenovacion", sel.texto("tokenRenovacion")));
        assertThat(renovada.estado()).as(renovada.cuerpo().toString()).isEqualTo(200);
        assertThat(registros(condicion)).hasSize(1);
    }

    @Test
    void fallaDelRegistroNoHaceFallarLaOperacion() throws Exception {
        double antes = metricas.counter("gestion.auditoria.fallos").count();
        sql(baseDe(e.id()), "ALTER TABLE auditoria RENAME TO auditoria_movida");
        try {
            Respuesta p = post_("/api/v1/productos", e.token(), Map.of("codigo", "AUD-3", "nombre", "Sal",
                    "unidad", "UND", "costo", 1, "precio", 2));
            assertThat(p.estado()).isEqualTo(201);
            assertThat(metricas.counter("gestion.auditoria.fallos").count()).isEqualTo(antes + 1);
        } finally {
            sql(baseDe(e.id()), "ALTER TABLE auditoria_movida RENAME TO auditoria");
        }
    }

    @Test
    void laBaseRechazaModificarLaAuditoria() throws Exception {
        assertThat(post_("/api/v1/productos", e.token(), Map.of("codigo", "AUD-4", "nombre", "Té",
                "unidad", "UND", "costo", 1, "precio", 2)).estado()).isEqualTo(201);
        String base = baseDe(e.id());
        assertThatThrownBy(() -> sql(base, "UPDATE auditoria SET ruta = 'x'")).hasMessageContaining("solo lectura");
        assertThatThrownBy(() -> sql(base, "DELETE FROM auditoria")).hasMessageContaining("solo lectura");
        assertThatThrownBy(() -> sql(base, "TRUNCATE auditoria")).hasMessageContaining("solo lectura");
        assertThat(registros("TRUE")).isNotEmpty();

        // La depuración sí puede borrar, con la variable de su transacción.
        try (Connection c = DriverManager.getConnection(urlBase(base), "postgres", "")) {
            c.setAutoCommit(false);
            try (Statement st = c.createStatement()) {
                st.execute("SET LOCAL app.depurando_auditoria = 'on'");
                st.execute("DELETE FROM auditoria");
            }
            c.commit();
        }
        assertThat(registros("TRUE")).isEmpty();
    }
}
