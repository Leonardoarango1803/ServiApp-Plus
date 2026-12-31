package pe.gestion.caja;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio limitar-caja-e-inventario-por-sede (issue #15): un usuario limitado a NORTE no ve ni cambia las cajas, las
 * sesiones ni el fondo de CENTRO, y no manda dinero a sus cuentas ni a sus empleados.
 */
class CajaPorSedeTest extends PruebaCaja {

    private static final String S = "/api/v1/cajas/sesiones/";

    private String centro;
    private String norte;
    private String cajaCentro;
    private String cajaNorte;
    private String sesionCentro;
    private String delNorte;

    private JsonNode ok(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isBetween(200, 299);
        return r.cuerpo();
    }

    private String crear(String url, Map<String, ?> cuerpo) {
        return ok(post_(url, e.token(), cuerpo)).path("id").asText();
    }

    private static void prohibidas(Map<String, Supplier<Respuesta>> casos) {
        List<String> fallas = new ArrayList<>();
        casos.forEach((nombre, caso) -> {
            Respuesta r = caso.get();
            if (r.estado() != 403 || !"SEDE_NO_PERMITIDA".equals(r.codigo())) {
                fallas.add(nombre + ": " + r.estado() + " " + r.cuerpo());
            }
        });
        assertThat(fallas).isEmpty();
    }

    private String usuarioDe(String nombre, String... sedes) {
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = crear("/api/v1/roles", Map.of("nombre", "Rol " + nombre, "permisos", permisos));
        String correo = nombre + e.ruc() + "@empresa.test";
        String id = ok(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre, "claveTemporal", CLAVE,
                "roles", Set.of(rol)))).path("id").asText();
        ok(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(sedes), "sedePorDefectoId",
                sedes[0])));
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    private String cuenta(String nombre, String sede) {
        Map<String, Object> m = new HashMap<>(Map.of("nombre", nombre, "tipo", "BANCO", "entidad", "BCP"));
        if (sede != null) m.put("sedeId", sede);
        return crear("/api/v1/cuentas-dinero", m);
    }

    private Respuesta depositar(String sesion, String cuenta) {
        return post_(S + sesion + "/movimientos", delNorte, Map.of("tipo", "EGRESO", "categoria", "DEPOSITO_BANCO",
                "monto", 100, "motivo", "Depósito", "cuentaId", cuenta));
    }

    private JsonNode verFondo(String sede) {
        return ok(get_("/api/v1/fondo-guardado?sedeId=" + sede, e.token()));
    }

    @BeforeEach
    void prepararSedes() {
        ok(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO")));
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        norte = crear("/api/v1/sedes", Map.of("codigo", "NORTE", "nombre", "Norte"));
        cajaCentro = crear("/api/v1/cajas", Map.of("sedeId", centro, "codigo", "CC", "nombre", "Caja Centro"));
        cajaNorte = crear("/api/v1/cajas", Map.of("sedeId", norte, "codigo", "CN", "nombre", "Caja Norte"));
        sesionCentro = abrirOk(e.token(), cajaCentro, 200);
        delNorte = usuarioDe("norte", norte);
    }

    @Test
    void sesionesYCajasDeOtraSede() {
        JsonNode antes = sesion(e.token(), sesionCentro);
        assertThat(get_(S + sesionCentro, delNorte).estado()).isEqualTo(404);
        String libre = crear("/api/v1/cajas", Map.of("sedeId", centro, "codigo", "C2", "nombre", "Libre"));
        String apagada = crear("/api/v1/cajas", Map.of("sedeId", centro, "codigo", "C3", "nombre", "Apagada"));
        ok(put_("/api/v1/cajas/" + apagada, e.token(), Map.of("activo", false)));
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("movimiento", () -> movimiento(delNorte, sesionCentro, "EGRESO", "SERVICIOS", 10, "Luz", null));
        casos.put("separar", () -> separar(delNorte, sesionCentro, 10, null));
        casos.put("contar", () -> contar(delNorte, sesionCentro, 200));
        casos.put("pasar del fondo", () -> post_("/api/v1/fondo-guardado/pases-a-caja", delNorte, Map.of("sesionId",
                sesionCentro, "monto", 10, "responsable", "Leo", "motivo", "Sencillo")));
        casos.put("cerrar", () -> cerrar(delNorte, sesionCentro, Map.of("contado", 200)));
        casos.put("abrir", () -> abrir(delNorte, libre, 10));
        casos.put("abrir una desactivada", () -> abrir(delNorte, apagada, 10));
        casos.put("editar", () -> put_("/api/v1/cajas/" + libre, delNorte, Map.of("nombre", "Otra", "activo", false)));
        casos.put("desactivar con sesión", () -> put_("/api/v1/cajas/" + cajaCentro, delNorte, Map.of("activo", false)));
        prohibidas(casos);
        assertThat(sesion(e.token(), sesionCentro)).isEqualTo(antes);
        for (JsonNode c : ok(get_("/api/v1/cajas?sedeId=" + centro, e.token()))) {
            if (c.path("id").asText().equals(libre)) {
                assertThat(c.path("nombre").asText()).isEqualTo("Libre");
                assertThat(c.path("activo").asBoolean()).isTrue();
            }
        }
        ok(cerrar(e.token(), sesionCentro, Map.of("contado", 200)));
        prohibidas(Map.of("cerrar una cerrada", () -> cerrar(delNorte, sesionCentro, Map.of("contado", 200))));

        // En su sede sí puede
        String propia = abrirOk(delNorte, cajaNorte, 50);
        ok(get_(S + propia, delNorte));
        ok(separar(delNorte, propia, 10, null));
        ok(post_("/api/v1/fondo-guardado/pases-a-caja", delNorte, Map.of("sesionId", propia, "monto", 10, "responsable",
                "Leo", "motivo", "Sencillo")));
        ok(contar(delNorte, propia, 50));
        ok(cerrar(delNorte, propia, Map.of("contado", 50)));
        ok(put_("/api/v1/cajas/" + cajaNorte, delNorte, Map.of("nombre", "Caja 1")));
        assertThat(get_(S + UUID.randomUUID(), delNorte).estado()).isEqualTo(404);
        assertThat(cerrar(delNorte, UUID.randomUUID().toString(), Map.of("contado", 1)).estado()).isEqualTo(404);
    }

    @Test
    void quienPierdeLaSedeNoSigueConSuSesion() {
        String correo = "caj" + e.ruc() + "@empresa.test";
        String rol = crear("/api/v1/roles", Map.of("nombre", "Cajera", "permisos", Set.of("CAJA:VER", "CAJA:OPERAR")));
        String id = ok(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Caj", "claveTemporal", CLAVE,
                "roles", Set.of(rol)))).path("id").asText();
        String url = "/api/v1/usuarios/" + id + "/sedes";
        ok(put_(url, e.token(), Map.of("sedeIds", List.of(norte), "sedePorDefectoId", norte)));
        String suya = abrirOk(tokenEmpresa(correo, CLAVE, e.id()), cajaNorte, 50);
        ok(put_(url, e.token(), Map.of("sedeIds", List.of(centro), "sedePorDefectoId", centro)));
        String token = tokenEmpresa(correo, CLAVE, e.id());
        assertThat(get_(S + suya, token).estado()).isEqualTo(404);
        prohibidas(Map.of("cerrar", () -> cerrar(token, suya, Map.of("contado", 50))));
        // La cierra un supervisor de la sede
        ok(cerrar(delNorte, suya, Map.of("contado", 50)));
    }

    @Test
    void depositosYAdelantosAOtraSede() {
        String propia = abrirOk(delNorte, cajaNorte, 500);
        ok(post_("/api/v1/fondo-guardado/entradas", delNorte, Map.of("categoria", "APORTE_DUENO", "monto", 500,
                "motivo", "Aporte")));
        String ajena = cuenta("Banco Centro", centro);
        String cerrada = cuenta("Banco viejo", centro);
        ok(patch_("/api/v1/cuentas-dinero/" + cerrada + "/estado", e.token(), Map.of("activo", false)));
        String puesto = crear("/api/v1/personal/puestos", Map.of("nombre", "Ayudante", "tipoRemuneracion", "SEMANAL",
                "montoBase", 300, "vigenteDesde", "2026-01-01"));
        Map<String, Object> ficha = new HashMap<>(Map.of("tipoDocumento", "DNI", "numeroDocumento", "45000001", "nombres",
                "Brígida", "apellidos", "Prueba", "puestoId", puesto, "fechaIngreso", "2026-01-01", "sedeId", centro));
        String deCentro = crear("/api/v1/personal/empleados", ficha);
        ficha.putAll(Map.of("numeroDocumento", "45000002", "sedeId", norte));
        String deNorte = crear("/api/v1/personal/empleados", ficha);
        JsonNode sesion = sesion(delNorte, propia);
        JsonNode fondo = verFondo(norte);
        Map<String, Object> salida = Map.of("categoria", "DEPOSITO_BANCO", "monto", 100, "responsable", "Leo", "motivo",
                "Depósito", "numeroOperacion", "1", "cuentaId", ajena);
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("depósito desde la caja", () -> depositar(propia, ajena));
        casos.put("a una cuenta inactiva", () -> depositar(propia, cerrada));
        casos.put("depósito desde el fondo", () -> post_("/api/v1/fondo-guardado/salidas", delNorte, salida));
        casos.put("adelanto", () -> movimiento(delNorte, propia, "EGRESO", "ADELANTO_PERSONAL", 50, "Adelanto", deCentro));
        casos.put("pago", () -> movimiento(delNorte, propia, "EGRESO", "PAGO_PERSONAL", 50, "Pago", deCentro));
        prohibidas(casos);
        assertThat(sesion(delNorte, propia)).isEqualTo(sesion);
        assertThat(verFondo(norte)).isEqualTo(fondo);
        assertThat(ok(get_("/api/v1/personal/empleados/" + deCentro + "/cargos", e.token())).path("cargos")).isEmpty();

        ok(depositar(propia, cuenta("Banco de la empresa", null)));
        ok(depositar(propia, cuenta("Banco Norte", norte)));
        ok(movimiento(delNorte, propia, "EGRESO", "ADELANTO_PERSONAL", 50, "Adelanto", deNorte));
    }

    @Test
    void apartadosDeOtraSede() {
        String conSaldo = crear("/api/v1/fondo-guardado/apartados", Map.of("sedeId", centro, "nombre", "Alquiler"));
        ok(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO", "monto", 500,
                "motivo", "Aporte", "sedeId", centro, "apartadoId", conSaldo)));
        String vacio = crear("/api/v1/fondo-guardado/apartados", Map.of("sedeId", centro, "nombre", "Vacío"));
        JsonNode antes = verFondo(centro);
        prohibidas(Map.of(
                "con saldo", () -> post_("/api/v1/fondo-guardado/apartados/" + conSaldo + "/cierre", delNorte, Map.of()),
                "vacío", () -> post_("/api/v1/fondo-guardado/apartados/" + vacio + "/cierre", delNorte, Map.of())));
        assertThat(verFondo(centro)).isEqualTo(antes);
        String propio = crear("/api/v1/fondo-guardado/apartados", Map.of("sedeId", norte, "nombre", "Luz"));
        ok(post_("/api/v1/fondo-guardado/apartados/" + propio + "/cierre", delNorte, Map.of()));
    }

    @Test
    void cerrarUnApartadoVeElDineroQueEntraALaVez() throws Exception {
        ok(post_("/api/v1/fondo-guardado/entradas", delNorte, Map.of("categoria", "APORTE_DUENO", "monto", 50,
                "motivo", "Aporte")));
        String id = crear("/api/v1/fondo-guardado/apartados", Map.of("sedeId", norte, "nombre", "Luz"));
        try (Connection otra = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             Statement st = otra.createStatement()) {
            otra.setAutoCommit(false);
            st.execute("UPDATE fondo_guardado SET saldo_general = 0 WHERE sede_id = '" + norte + "'");
            st.execute("UPDATE fondo_apartado SET saldo = 50 WHERE id = '" + id + "'");
            CompletableFuture<Respuesta> r = CompletableFuture.supplyAsync(
                    () -> post_("/api/v1/fondo-guardado/apartados/" + id + "/cierre", delNorte, Map.of()));
            Thread.sleep(1500);
            assertThat(r.isDone()).isFalse();
            otra.commit();
            assertThat(r.get(30, TimeUnit.SECONDS).codigo()).isEqualTo("APARTADO_CON_SALDO");
        }
    }

    @Test
    void configuracionDeTodaLaEmpresa() {
        String url = "/api/v1/cajas/configuracion";
        JsonNode antes = ok(get_(url + "?sedeId=" + centro, e.token()));
        prohibidas(Map.of("sin sede", () -> put_(url, delNorte, Map.of("modoCaja", "COMPARTIDA", "toleranciaCaja", 99)),
                "parámetro general", () -> put_("/api/v1/parametros/MODO_CAJA", delNorte, Map.of("valor", "COMPARTIDA")),
                "tolerancia general", () -> put_("/api/v1/parametros/TOLERANCIA_CAJA", delNorte, Map.of("valor", "99")),
                "caja obligatoria", () -> put_("/api/v1/parametros/CAJA_OBLIGATORIA", delNorte, Map.of("valor", "true")),
                "otra sede", () -> put_(url, delNorte, Map.of("sedeId", centro, "toleranciaCaja", 99))));
        assertThat(ok(get_(url + "?sedeId=" + centro, e.token()))).isEqualTo(antes);
        ok(put_(url, delNorte, Map.of("sedeId", norte, "toleranciaCaja", 5)));
        ok(put_(url, e.token(), Map.of("toleranciaCaja", 3)));
        ok(put_("/api/v1/parametros/TOLERANCIA_CAJA", delNorte, Map.of("valor", "4", "sedeId", norte)));
        ok(put_("/api/v1/parametros/TOLERANCIA_CAJA", e.token(), Map.of("valor", "2")));
        ok(put_("/api/v1/parametros/PLAZO_CREDITO_DIAS", delNorte, Map.of("valor", "15")));
    }
}
