package pe.gestion.soporte;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import jakarta.servlet.http.Cookie;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import pe.gestion.plataforma.empresas.Aprovisionador;

/**
 * Base de las pruebas de integración: PostgreSQL embebido real (sin Docker), un único
 * contexto de Spring compartido y utilidades para registrar empresas y autenticarse.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(CanalesDePrueba.class)
public abstract class PruebaIntegracion {

    public static final String OPERADOR = "operador@plataforma.test";
    public static final String CLAVE = "ClaveSegura123";

    private static final EmbeddedPostgres POSTGRES;
    private static final AtomicLong SECUENCIA_RUC = new AtomicLong(System.nanoTime() % 100_000_000L);

    static {
        try {
            POSTGRES = EmbeddedPostgres.builder().start();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo iniciar PostgreSQL embebido", e);
        }
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry r) {
        r.add("app.bd.url-plantilla", () -> "jdbc:postgresql://localhost:" + POSTGRES.getPort() + "/{bd}");
        r.add("app.bd.usuario", () -> "postgres");
        r.add("app.bd.clave", () -> "");
        r.add("app.aprovisionamiento.programado", () -> "false");
        r.add("app.notificaciones.programado", () -> "false");
        r.add("app.precios.programado", () -> "false");
        r.add("app.tienda-web.programado", () -> "false");
        r.add("app.tienda-web.aviso-sincrono", () -> "true");
        r.add("app.pagos.programado", () -> "false");
        r.add("app.pagos.procesamiento-sincrono", () -> "true");
        r.add("app.pagos.url-publica", () -> "https://api.plataforma.test");
        r.add("app.pagos.clave-cifrado", PruebaIntegracion::claveAleatoria);
        r.add("app.mesa-ayuda.programado", () -> "false");
        r.add("app.mesa-ayuda.procesamiento-sincrono", () -> "true");
        r.add("app.mesa-ayuda.url-publica", () -> "https://api.plataforma.test");
        r.add("app.mesa-ayuda.clave-cifrado", PruebaIntegracion::claveAleatoria);
        r.add("app.facturacion.programado", () -> "false");
        r.add("app.facturacion.procesamiento-sincrono", () -> "true");
        r.add("app.facturacion.clave-cifrado", PruebaIntegracion::claveAleatoria);
        r.add("app.respaldos.programado", () -> "false");
        r.add("app.auditoria.programado", () -> "false");
        r.add("app.respaldos.clave-cifrado", PruebaIntegracion::claveAleatoria);
        r.add("app.respaldos.directorio", () -> System.getProperty("java.io.tmpdir") + "/gestion-respaldos-pruebas");
        r.add("app.tienda-web.sal", () -> "sal-de-pruebas");
        r.add("app.tienda-web.plantilla-pedido", () -> "aviso_pedido");
        r.add("app.archivos.dir", () -> System.getProperty("java.io.tmpdir") + "/gestion-archivos-pruebas");
        r.add("app.notificaciones.correo.remitente", () -> "avisos@plataforma.test");
        r.add("app.notificaciones.url-app", () -> "https://app.plataforma.test");
        r.add("app.aprovisionamiento.migrar-al-arrancar", () -> "false");
        r.add("app.auth.solicitudes-por-minuto-ip", () -> "1000000");
        r.add("app.auth.invitaciones.url-aceptacion", () -> "https://app.plataforma.test/invitacion");
        r.add("app.auth.contrasena.url-enlace", () -> "https://app.plataforma.test/contrasena");
        r.add("app.plataforma.operador.correo", () -> OPERADOR);
        r.add("app.plataforma.operador.clave", () -> CLAVE);
    }

    /** Clave de cifrado de pagos generada para cada ejecución: 32 bytes aleatorios en base64. */
    private static final String CLAVE_PAGOS;

    static {
        byte[] b = new byte[32];
        new java.security.SecureRandom().nextBytes(b);
        CLAVE_PAGOS = java.util.Base64.getEncoder().encodeToString(b);
    }

    private static String claveAleatoria() {
        return CLAVE_PAGOS;
    }

    @Autowired
    protected MockMvc mvc;

    /** Tope de registros públicos para toda la suite: las pruebas registran muchas más empresas que el de producción. */
    protected static final String TOPE_REGISTROS_PRUEBAS = "1000000";
    /**
     * Tope por fuente para toda la suite: todas las pruebas registran desde la misma IP. Pasa el máximo del parámetro,
     * así que se fija por SQL y no por la API.
     */
    protected static final String TOPE_REGISTROS_FUENTE_PRUEBAS = "1000000";
    private static final java.util.concurrent.atomic.AtomicBoolean TOPE_AJUSTADO = new java.util.concurrent.atomic.AtomicBoolean();

    @org.junit.jupiter.api.BeforeEach
    void ajustarTopeDeRegistros() {
        if (TOPE_AJUSTADO.compareAndSet(false, true)) {
            sql(CONTROL, "UPDATE plataforma.parametro_global SET valor = '" + TOPE_REGISTROS_PRUEBAS
                    + "' WHERE codigo = 'REGISTROS_PUBLICOS_POR_DIA'");
            restaurarTopePorFuente();
        }
    }

    @Autowired
    protected ObjectMapper mapper;

    @Autowired
    protected Aprovisionador aprovisionador;

    @Autowired
    protected CanalesDePrueba.CorreoPlataformaDePrueba correoPlataforma;

    // ---------- HTTP ----------

    /** {@code renovacion} es el token de la cookie de sesión que entregó la respuesta; vacío si la borró. */
    public record Respuesta(int estado, JsonNode cuerpo, String renovacion) {
        public Respuesta(int estado, JsonNode cuerpo) { this(estado, cuerpo, null); }
        public String texto(String campo) { return cuerpo.path(campo).asText(); }
        public UUID id() { return UUID.fromString(cuerpo.path("id").asText()); }
        public String codigo() { return cuerpo.path("codigo").asText(); }
        public BigDecimal decimal(String campo) { return new BigDecimal(cuerpo.path(campo).asText()); }
    }

    protected Respuesta ejecutar(MockHttpServletRequestBuilder peticion, String token, Object cuerpo) {
        try {
            if (token != null) {
                peticion.header("Authorization", "Bearer " + token);
            }
            if (cuerpo != null) {
                peticion.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(cuerpo));
            }
            MvcResult r = mvc.perform(peticion).andReturn();
            String texto = r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            String tipo = r.getResponse().getContentType();
            JsonNode json = texto.isBlank() ? mapper.createObjectNode()
                    : tipo != null && !tipo.contains("json") ? mapper.getNodeFactory().textNode(texto)
                    : mapper.readTree(texto);
            Cookie sesion = r.getResponse().getCookie(COOKIE_SESION);
            return new Respuesta(r.getResponse().getStatus(), json, sesion == null ? null : sesion.getValue());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected Respuesta get_(String url, String token) { return ejecutar(get(url), token, null); }
    protected Respuesta post_(String url, String token, Object cuerpo) { return ejecutar(post(url), token, cuerpo); }
    protected Respuesta put_(String url, String token, Object cuerpo) { return ejecutar(put(url), token, cuerpo); }
    protected Respuesta patch_(String url, String token, Object cuerpo) { return ejecutar(patch(url), token, cuerpo); }
    protected Respuesta delete_(String url, String token) { return ejecutar(delete(url), token, null); }

    // ---------- Autenticación ----------

    protected Respuesta login(String correo, String clave) {
        return post_("/api/v1/auth/sesiones", null, Map.of("correo", correo, "clave", clave));
    }

    /** Elige la empresa con el token de acceso y la cookie de esa sesión, que queda gastada si se acepta. */
    protected Respuesta elegirEmpresa(Respuesta sesion, UUID empresaId) {
        return ejecutar(put("/api/v1/auth/sesiones/actual/empresa")
                .cookie(new Cookie(COOKIE_SESION, sesion.renovacion())), sesion.texto("tokenAcceso"),
                Map.of("empresaId", empresaId));
    }

    protected static final String COOKIE_SESION = "serviapp_renovacion";

    protected Respuesta renovar(String renovacion) {
        return ejecutar(post("/api/v1/auth/sesiones/renovacion").cookie(new Cookie(COOKIE_SESION, renovacion)), null,
                null);
    }

    protected Respuesta cerrarSesion(String renovacion) {
        return ejecutar(post("/api/v1/auth/sesiones/cierre").cookie(new Cookie(COOKIE_SESION, renovacion)), null, null);
    }

    /** Acepta la última invitación enviada a ese correo, con la clave indicada (puede ser null). */
    protected Respuesta aceptarInvitacion(String correo, String clave) {
        Map<String, Object> cuerpo = new java.util.HashMap<>();
        cuerpo.put("token", correoPlataforma.ultimoToken(correo));
        if (clave != null) cuerpo.put("clave", clave);
        return post_("/api/v1/auth/invitaciones/aceptacion", null, cuerpo);
    }

    /**
     * Invita un usuario a la empresa del token y acepta la invitación desde el enlace enviado, con la clave de
     * {@code claveTemporal} o {@link #CLAVE}. Devuelve la respuesta de la invitación.
     */
    protected Respuesta invitarYAceptar(String token, Map<String, ?> invitacion) {
        Respuesta r = post_("/api/v1/usuarios", token, invitacion);
        if (r.estado() == 201) {
            Object clave = invitacion.containsKey("claveTemporal") ? invitacion.get("claveTemporal") : CLAVE;
            Respuesta a = aceptarInvitacion((String) invitacion.get("correo"), (String) clave);
            if (a.estado() != 200) {
                throw new IllegalStateException("No se pudo aceptar la invitación: " + a.cuerpo());
            }
        }
        return r;
    }

    /** Un rol sin permisos, para usuarios cuyo rol no importa en la prueba: invitar exige al menos uno. */
    protected java.util.Set<String> rolMinimo(String token) {
        for (JsonNode rol : get_("/api/v1/roles", token).cuerpo()) {
            if ("Sin permisos".equals(rol.path("nombre").asText())) {
                return java.util.Set.of(rol.path("id").asText());
            }
        }
        return java.util.Set.of(post_("/api/v1/roles", token, Map.of("nombre", "Sin permisos",
                "permisos", java.util.Set.of())).texto("id"));
    }

    protected Respuesta crearClaveInicial(String correo, String claveTemporal, String clave) {
        return post_("/api/v1/auth/clave-inicial", null,
                Map.of("correo", correo, "claveTemporal", claveTemporal, "clave", clave));
    }

    /** Crea la contraseña {@link #CLAVE} con la clave temporal de un acceso entregado en pantalla. */
    protected void crearContrasena(String correo, Respuesta creada) {
        Respuesta r = crearClaveInicial(correo, creada.cuerpo().path("accesoNuevo").path("claveTemporal").asText(), CLAVE);
        if (r.estado() != 200) {
            throw new IllegalStateException("No se creó la contraseña: " + r.cuerpo() + " tras " + creada.cuerpo());
        }
    }

    /** Un operador creado por la plataforma que ya creó su contraseña, {@link #CLAVE}. */
    protected Respuesta crearOperador(String correo, String rol) {
        Respuesta r = post_("/api/v1/plataforma/operadores", tokenOperador(), Map.of("correo", correo,
                "nombre", "Operador " + rol, "rol", rol, "entrega", "PANTALLA"));
        if (r.estado() != 201) {
            throw new IllegalStateException("No se creó el operador: " + r.cuerpo());
        }
        crearContrasena(correo, r);
        return r;
    }

    protected String tokenOperador() {
        return login(OPERADOR, CLAVE).texto("tokenAcceso");
    }

    protected String tokenEmpresa(String correo, String clave, UUID empresaId) {
        Respuesta r = elegirEmpresa(login(correo, clave), empresaId);
        if (r.estado() != 200) {
            throw new IllegalStateException("No se pudo seleccionar la empresa: " + r.cuerpo());
        }
        return r.texto("tokenAcceso");
    }

    // ---------- Empresas ----------

    public record EmpresaPrueba(UUID id, String ruc, String adminCorreo, String token) {}

    protected String nuevoRuc() {
        return "20" + String.format("%09d", SECUENCIA_RUC.incrementAndGet() % 1_000_000_000L);
    }

    protected Map<String, Object> solicitudRegistro(String ruc, String rubro, String adminCorreo) {
        return Map.of(
                "ruc", ruc,
                "razonSocial", "Empresa " + ruc,
                "rubro", rubro,
                "correoContacto", "contacto" + ruc + "@empresa.test",
                "administrador", Map.of("correo", adminCorreo, "nombre", "Admin " + ruc, "clave", CLAVE),
                "captchaToken", "ok");
    }

    protected UUID registrar(String rubro, String adminCorreo) {
        Respuesta r = post_("/api/v1/registro", null, solicitudRegistro(nuevoRuc(), rubro, adminCorreo));
        if (r.estado() != 202) {
            throw new IllegalStateException("Registro fallido: " + r.cuerpo());
        }
        return UUID.fromString(r.texto("empresaId"));
    }

    /**
     * Consulta el estado de un registro público con el {@code tokenEstado} que devolvió el registro, en la cabecera
     * {@code X-Token-Registro}; con {@code tokenEstado} nulo consulta sin la cabecera.
     */
    protected Respuesta estadoRegistro(UUID empresaId, String tokenEstado) {
        MockHttpServletRequestBuilder peticion = get("/api/v1/registro/" + empresaId + "/estado");
        if (tokenEstado != null) {
            peticion.header("X-Token-Registro", tokenEstado);
        }
        return ejecutar(peticion, null, null);
    }

    /** Registra una empresa de prueba, la aprovisiona y devuelve un token de su administrador. */
    protected EmpresaPrueba nuevaEmpresa(String rubro) {
        String ruc = nuevoRuc();
        String correo = "admin" + ruc + "@empresa.test";
        Respuesta r = post_("/api/v1/registro", null, solicitudRegistro(ruc, rubro, correo));
        if (r.estado() != 202) {
            throw new IllegalStateException("Registro fallido: " + r.cuerpo());
        }
        UUID id = UUID.fromString(r.texto("empresaId"));
        aprovisionador.procesarPendientes();
        return new EmpresaPrueba(id, ruc, correo, tokenEmpresa(correo, CLAVE, id));
    }

    /** Registra una empresa por la plataforma; su administrador ya creó su contraseña, {@link #CLAVE}. */
    protected Respuesta registrarPorPlataforma(String token, String ruc, String rubro, String correo, String plan,
                                               boolean prioritaria) {
        Respuesta r = post_("/api/v1/plataforma/empresas", token, Map.of(
                "empresa", solicitudRegistro(ruc, rubro, correo), "plan", plan, "prioritaria", prioritaria,
                "entrega", "PANTALLA"));
        if (r.estado() == 202) {
            crearContrasena(correo, r);
        }
        return r;
    }

    protected EmpresaPrueba nuevaEmpresa() {
        return nuevaEmpresa("GENERAL");
    }

    // ---------- SQL directo ----------

    /** Vuelve el tope por fuente del registro público al de la suite (cambio limite-registro-por-fuente). */
    protected static void restaurarTopePorFuente() {
        sql(CONTROL, "UPDATE plataforma.parametro_global SET valor = '" + TOPE_REGISTROS_FUENTE_PRUEBAS
                + "' WHERE codigo = 'REGISTROS_PUBLICOS_POR_FUENTE_DIA'");
    }

    protected static void sql(String baseDatos, String sentencia) {
        try (Connection c = DriverManager.getConnection(
                "jdbc:postgresql://localhost:" + POSTGRES.getPort() + "/" + baseDatos, "postgres", "");
             Statement st = c.createStatement()) {
            st.execute(sentencia);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Filas de una consulta directa, cada una como columna → valor en el orden de la consulta. */
    protected static java.util.List<java.util.Map<String, Object>> filas(String baseDatos, String consulta) {
        try (Connection c = DriverManager.getConnection(
                "jdbc:postgresql://localhost:" + POSTGRES.getPort() + "/" + baseDatos, "postgres", "");
             Statement st = c.createStatement();
             java.sql.ResultSet rs = st.executeQuery(consulta)) {
            java.util.List<java.util.Map<String, Object>> resultado = new java.util.ArrayList<>();
            int columnas = rs.getMetaData().getColumnCount();
            while (rs.next()) {
                java.util.Map<String, Object> fila = new java.util.LinkedHashMap<>();
                for (int i = 1; i <= columnas; i++) fila.put(rs.getMetaData().getColumnLabel(i), rs.getObject(i));
                resultado.add(fila);
            }
            return resultado;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    protected static final String CONTROL = "plataforma_control";

    /**
     * Lanza las operaciones, en orden, mientras otra conexión retiene una fila de la base de control: cada una empieza
     * cuando la anterior ya está esperando, y así se cruzan siempre igual. Devuelve sus respuestas.
     */
    @SafeVarargs
    protected static java.util.List<Respuesta> conLaFilaRetenida(String tablaYFila,
            java.util.function.Supplier<Respuesta>... operaciones) {
        try (var hilos = java.util.concurrent.Executors.newCachedThreadPool();
             Connection c = DriverManager.getConnection(urlBase(CONTROL), "postgres", "");
             Statement st = c.createStatement()) {
            c.setAutoCommit(false);
            st.execute("SELECT 1 FROM " + tablaYFila + " FOR UPDATE");
            java.util.List<java.util.concurrent.CompletableFuture<Respuesta>> enCurso = new java.util.ArrayList<>();
            for (var operacion : operaciones) {
                enCurso.add(java.util.concurrent.CompletableFuture.supplyAsync(operacion, hilos));
                int esperan = 0;
                for (int i = 0; i < 100 && esperan < enCurso.size(); i++) {
                    Thread.sleep(100);
                    st.execute("SELECT pg_stat_clear_snapshot()");
                    try (var rs = st.executeQuery("SELECT count(*) FROM pg_stat_activity WHERE datname = "
                            + "current_database() AND wait_event_type = 'Lock'")) {
                        rs.next();
                        esperan = rs.getInt(1);
                    }
                }
                if (esperan != enCurso.size()) {
                    throw new AssertionError("La operación " + enCurso.size() + " no espera (" + esperan + ")");
                }
            }
            c.commit();
            java.util.List<Respuesta> r = new java.util.ArrayList<>();
            for (var x : enCurso) r.add(x.get(30, java.util.concurrent.TimeUnit.SECONDS));
            return r;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** URL JDBC de una base del PostgreSQL embebido de las pruebas. */
    protected static String urlBase(String baseDatos) {
        return "jdbc:postgresql://localhost:" + POSTGRES.getPort() + "/" + baseDatos;
    }

    /** Corre hacia atrás {@code dias} días todas las fechas de la suscripción de la empresa (períodos, pagos y fin). */
    protected static void retrocederSuscripcion(UUID empresaId, long dias) {
        String id = "'" + empresaId + "'";
        sql(CONTROL, "UPDATE plataforma.periodo_suscripcion SET desde = desde - " + dias + ", hasta = hasta - " + dias
                + " WHERE empresa_id = " + id);
        sql(CONTROL, "UPDATE plataforma.pago_suscripcion SET desde = desde - " + dias + ", hasta = hasta - " + dias
                + " WHERE empresa_id = " + id);
        sql(CONTROL, "UPDATE plataforma.suscripcion SET inicio = inicio - " + dias + ", fin = fin - " + dias
                + " WHERE empresa_id = " + id);
        sql(CONTROL, "UPDATE plataforma.empresa SET vence_en = vence_en - " + dias + " WHERE id = " + id);
    }

    /** Fin del período cubierto de la empresa. */
    protected static java.time.LocalDate finSuscripcion(UUID empresaId) {
        return ((java.sql.Date) filas(CONTROL, "SELECT fin FROM plataforma.suscripcion WHERE empresa_id = '"
                + empresaId + "'").get(0).get("fin")).toLocalDate();
    }

    /**
     * Deja el fin de la suscripción {@code diasPasados} días antes de hoy (negativo: en el futuro). Luego hay que
     * correr {@code POST /plataforma/vencimientos/ejecucion}.
     */
    protected static void terminarSuscripcion(UUID empresaId, int diasPasados) {
        long dias = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), finSuscripcion(empresaId))
                + diasPasados;
        retrocederSuscripcion(empresaId, dias);
    }

    protected static String baseDe(UUID empresaId) {
        return "emp_" + empresaId.toString().replace("-", "");
    }

    protected static BigDecimal dec(String valor) {
        return new BigDecimal(valor);
    }
}
