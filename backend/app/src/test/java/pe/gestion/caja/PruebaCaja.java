package pe.gestion.caja;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Utilidades comunes para las pruebas de caja, fondo de guardado y adelantos. */
public abstract class PruebaCaja extends PruebaIntegracion {

    protected EmpresaPrueba e;
    protected String tienda;

    @BeforeEach
    protected void prepararEmpresa() {
        e = nuevaEmpresa();
        tienda = get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
    }

    // ---------- Configuración ----------

    protected void modoVentas(String modo) {
        assertThat(put_("/api/v1/ventas/configuracion", e.token(), Map.of("modo", modo)).estado()).isEqualTo(200);
    }

    /** Depósito con el banco escrito, como antes de FINANZAS: con el módulo activo el depósito pide la cuenta. */
    protected void sinFinanzas() {
        Respuesta r = patch_("/api/v1/modulos/FINANZAS", e.token(), Map.of("activo", false));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    }

    protected void configurarCaja(Map<String, Object> valores) {
        assertThat(put_("/api/v1/cajas/configuracion", e.token(), valores).estado()).isEqualTo(200);
    }

    /** Crea un usuario con los permisos indicados y devuelve su token. */
    protected String usuario(String nombre, Set<String> permisos) {
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol " + nombre, "permisos", permisos)).texto("id");
        String correo = nombre.toLowerCase() + e.ruc() + "@empresa.test";
        assertThat(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre,
                "claveTemporal", CLAVE, "roles", Set.of(rol))).estado()).isEqualTo(201);
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    /** El plan de prueba solo admite tres usuarios. */
    protected void planPro() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isEqualTo(200);
    }

    protected String cajero(String nombre) {
        return usuario(nombre, Set.of("CAJA:VER", "CAJA:OPERAR", "VENTAS:VER", "VENTAS:CREAR", "VENTAS:ANULAR"));
    }

    // ---------- Caja ----------

    protected String caja(String codigo) {
        Respuesta r = post_("/api/v1/cajas", e.token(), Map.of("codigo", codigo, "nombre", "Caja " + codigo));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    protected Respuesta abrir(String token, String caja, Object fondo) {
        return post_("/api/v1/cajas/sesiones", token, Map.of("cajaId", caja, "fondoInicial", fondo));
    }

    protected String abrirOk(String token, String caja, Object fondo) {
        Respuesta r = abrir(token, caja, fondo);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    protected Respuesta movimiento(String token, String sesion, String tipo, String categoria, Object monto, String motivo,
                         String empleado) {
        Map<String, Object> m = new HashMap<>(Map.of("tipo", tipo, "categoria", categoria, "monto", monto,
                "motivo", motivo));
        if (empleado != null) m.put("empleadoId", empleado);
        return post_("/api/v1/cajas/sesiones/" + sesion + "/movimientos", token, m);
    }

    protected void egreso(String token, String sesion, String categoria, Object monto, String motivo) {
        Respuesta r = movimiento(token, sesion, "EGRESO", categoria, monto, motivo, null);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    }

    protected Respuesta separar(String token, String sesion, Object monto, String apartado) {
        Map<String, Object> m = new HashMap<>(Map.of("monto", monto));
        if (apartado != null) m.put("apartadoId", apartado);
        return post_("/api/v1/cajas/sesiones/" + sesion + "/separaciones", token, m);
    }

    protected Respuesta contar(String token, String sesion, Object contado) {
        return post_("/api/v1/cajas/sesiones/" + sesion + "/conteos", token, Map.of("contado", contado));
    }

    protected Respuesta cerrar(String token, String sesion, Map<String, Object> datos) {
        return post_("/api/v1/cajas/sesiones/" + sesion + "/cierre", token, datos);
    }

    protected JsonNode sesion(String token, String sesion) {
        return get_("/api/v1/cajas/sesiones/" + sesion, token).cuerpo();
    }

    protected static BigDecimal d(JsonNode n) {
        return new BigDecimal(n.asText());
    }

    // ---------- Operaciones a la vez ----------

    /**
     * Lanza las operaciones en orden mientras otra conexión tiene tomado el bloqueo: cada una empieza cuando la anterior
     * ya espera. Con todas esperando aplica los cambios, suelta el bloqueo y devuelve las respuestas en el mismo orden.
     */
    @SafeVarargs
    protected final List<Respuesta> aLaVez(String bloqueo, List<String> cambios, Supplier<Respuesta>... operaciones)
            throws Exception {
        try (var c = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", ""); var st = c.createStatement()) {
            c.setAutoCommit(false);
            st.execute(bloqueo);
            List<CompletableFuture<Respuesta>> enCurso = new ArrayList<>();
            for (Supplier<Respuesta> operacion : operaciones) {
                enCurso.add(CompletableFuture.supplyAsync(operacion));
                boolean espera = false;
                for (int i = 0; i < 100 && !espera; i++) {
                    Thread.sleep(100);
                    espera = filas(baseDe(e.id()), "SELECT pid FROM pg_stat_activity WHERE datname = "
                            + "current_database() AND wait_event_type = 'Lock'").size() >= enCurso.size();
                }
                assertThat(espera).as("la operación " + enCurso.size() + " espera el bloqueo").isTrue();
            }
            for (String s : cambios) st.execute(s);
            c.commit();
            List<Respuesta> respuestas = new ArrayList<>();
            for (var r : enCurso) respuestas.add(r.get(30, TimeUnit.SECONDS));
            return respuestas;
        }
    }

    /** Bloqueo de una fila para {@link #aLaVez}. */
    protected static String fila(String tabla, String id) {
        return "SELECT 1 FROM " + tabla + " WHERE id = '" + id + "' FOR UPDATE";
    }

    // ---------- Ventas ----------

    protected String producto(String codigo, Object precio, Object stock) {
        String p = post_("/api/v1/productos", e.token(), Map.of("codigo", codigo, "nombre", "Producto " + codigo,
                "unidad", "UND", "costo", 1, "precio", precio)).texto("id");
        post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tienda, "motivo", "INVENTARIO_INICIAL",
                "lineas", List.of(Map.of("productoId", p, "cantidad", stock, "costoUnitario", 1))));
        return p;
    }

    protected static Map<String, Object> pago(String medio, Object monto) {
        return Map.of("medioPago", medio, "monto", monto);
    }

    protected Respuesta vender(String token, String producto, Object cantidad, List<Map<String, Object>> pagos, String caja) {
        Map<String, Object> s = new HashMap<>(Map.of("lineas", List.of(Map.of("productoId", producto,
                "cantidad", cantidad)), "pagos", pagos));
        if (caja != null) s.put("cajaId", caja);
        return post_("/api/v1/ventas", token, s);
    }

    // ---------- Personal ----------

    protected String empleado(String nombres, String dni) {
        String puesto = post_("/api/v1/personal/puestos", e.token(), Map.of("nombre", "Puesto " + dni,
                "tipoRemuneracion", "SEMANAL", "montoBase", 300.00, "vigenteDesde", "2026-01-01")).texto("id");
        Respuesta r = post_("/api/v1/personal/empleados", e.token(), Map.of("tipoDocumento", "DNI",
                "numeroDocumento", dni, "nombres", nombres, "apellidos", "Prueba", "puestoId", puesto,
                "fechaIngreso", "2026-01-01"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    // ---------- Fondo ----------

    protected String apartado(String nombre, Object meta, String fechaObjetivo) {
        Map<String, Object> m = new HashMap<>(Map.of("nombre", nombre));
        if (meta != null) m.put("meta", meta);
        if (fechaObjetivo != null) m.put("fechaObjetivo", fechaObjetivo);
        Respuesta r = post_("/api/v1/fondo-guardado/apartados", e.token(), m);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    protected JsonNode fondo() {
        return get_("/api/v1/fondo-guardado", e.token()).cuerpo();
    }

    protected JsonNode apartadoDe(JsonNode fondo, String id) {
        for (JsonNode a : fondo.path("apartados")) {
            if (a.path("id").asText().equals(id)) return a;
        }
        throw new AssertionError("Apartado no encontrado: " + id);
    }
}
