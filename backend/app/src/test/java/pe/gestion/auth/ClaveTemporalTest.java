package pe.gestion.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.auth.seguridad.LimitadorSolicitudesIp;
import pe.gestion.auth.seguridad.PropiedadesSeguridad;
import pe.gestion.auth.servicio.GeneradorClave;
import pe.gestion.soporte.PruebaIntegracion;

/** Cambio clave-temporal: escenarios de plataforma/autenticacion. */
class ClaveTemporalTest extends PruebaIntegracion {

    private static final String PROPIA = "MiPropiaClave9";

    @Autowired
    CuentasApi cuentas;

    private record Pendiente(UUID empresa, String correo, String clave) {}

    private Pendiente pendiente(String entrega) {
        String ruc = nuevoRuc();
        String correo = "ana" + ruc + "@empresa.test";
        Respuesta r = post_("/api/v1/plataforma/empresas", tokenOperador(), Map.of("empresa",
                solicitudRegistro(ruc, "GENERAL", correo), "plan", "PRUEBA", "prioritaria", false, "entrega", entrega));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        return new Pendiente(r.id(), correo, r.cuerpo().path("accesoNuevo").path("claveTemporal").asText());
    }

    private Pendiente conClave() {
        Pendiente p = pendiente("PANTALLA");
        assertThat(p.clave()).matches("([a-hj-km-np-z2-9]{4}-){2}[a-hj-km-np-z2-9]{4}");
        return p;
    }

    private Respuesta conEnlace(String token, String clave) {
        return post_("/api/v1/auth/contrasena", null, Map.of("token", token, "clave", clave));
    }

    private static void vencer(String correo) {
        // 73 horas después de emitirlo, con el plazo de 72.
        sql(CONTROL, "UPDATE auth.usuario SET acceso_pendiente_hasta = acceso_pendiente_hasta - interval '73 hours' "
                + "WHERE correo = '" + correo + "'");
        sql(CONTROL, "UPDATE auth.enlace_contrasena SET expira_en = expira_en - interval '73 hours' WHERE usuario_id = "
                + "(SELECT id FROM auth.usuario WHERE correo = '" + correo + "')");
    }

    private void generica(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(401);
        assertThat(r.texto("detail")).isEqualTo("Credenciales inválidas");
        assertThat(r.renovacion()).isNull();
    }

    private void sinTokens(Respuesta r, String codigo) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo(codigo);
        assertThat(r.cuerpo().has("tokenAcceso")).isFalse();
        assertThat(r.renovacion()).isNull();
    }

    // ---------- Clave temporal ----------

    @Test
    void lasClavesSonDistintas() {
        Set<String> claves = new HashSet<>();
        for (int i = 0; i < 1000; i++) claves.add(GeneradorClave.nueva());
        assertThat(claves).hasSize(1000).allMatch(c -> c.matches("([a-hj-km-np-z2-9]{4}-){2}[a-hj-km-np-z2-9]{4}"));
        assertThat(conClave().clave()).isNotEqualTo(conClave().clave());
    }

    @Test
    void primerIngreso() {
        Pendiente p = conClave();
        assertThat(filas(CONTROL, "SELECT hash_clave FROM auth.usuario WHERE correo = '" + p.correo() + "'").toString())
                .doesNotContain(p.clave());
        sinTokens(login(p.correo(), p.clave()), "CLAVE_POR_CAMBIAR");
        generica(login(p.correo(), "otra-clave-mala"));
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.token_renovacion t JOIN auth.usuario u ON u.id = t.usuario_id "
                + "WHERE u.correo = '" + p.correo() + "'")).isEmpty();

        Respuesta sesion = crearClaveInicial(p.correo(), p.clave(), PROPIA);
        assertThat(sesion.estado()).as(sesion.cuerpo().toString()).isEqualTo(200);
        assertThat(sesion.texto("tokenAcceso")).isNotBlank();
        aprovisionador.procesarPendientes();
        assertThat(elegirEmpresa(sesion, p.empresa()).estado()).isEqualTo(200);
        assertThat(login(p.correo(), PROPIA).estado()).isEqualTo(200);

        // Ya usada: ni entra ni cambia la contraseña.
        generica(login(p.correo(), p.clave()));
        generica(crearClaveInicial(p.correo(), p.clave(), "OtraClave555"));
        assertThat(login(p.correo(), PROPIA).estado()).isEqualTo(200);
        // Con la contraseña propia, la ruta tampoco sirve.
        generica(crearClaveInicial(p.correo(), PROPIA, "OtraClave555"));
        assertThat(login(p.correo(), PROPIA).estado()).isEqualTo(200);
    }

    @Test
    void claveTemporalVencida() {
        Pendiente p = conClave();
        vencer(p.correo());
        sinTokens(login(p.correo(), p.clave()), "CLAVE_TEMPORAL_VENCIDA");
        sinTokens(crearClaveInicial(p.correo(), p.clave(), PROPIA), "CLAVE_TEMPORAL_VENCIDA");
        generica(login(p.correo(), PROPIA));
    }

    @Test
    void contrasenaNoValida() {
        Pendiente p = conClave();
        for (String mala : List.of("corta", p.clave(), "ñ".repeat(37))) {
            Respuesta r = crearClaveInicial(p.correo(), p.clave(), mala);
            assertThat(r.estado()).isEqualTo(400);
            assertThat(r.cuerpo().path("errores").findValuesAsText("campo")).containsExactly("clave");
        }
        // Lo mismo con una temporal equivocada: el rechazo no dice si era correcta.
        assertThat(crearClaveInicial(p.correo(), "mala-mala-mala", "corta").estado()).isEqualTo(400);
        assertThat(crearClaveInicial(p.correo(), p.clave(), PROPIA).estado()).isEqualTo(200);
    }

    @Test
    void dosSolicitudesALaVez() {
        Pendiente p = conClave();
        List<Respuesta> r = conLaFilaRetenida("auth.usuario WHERE correo = '" + p.correo() + "'",
                () -> crearClaveInicial(p.correo(), p.clave(), PROPIA),
                () -> crearClaveInicial(p.correo(), p.clave(), "OtraClave555"));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 401);
        assertThat(login(p.correo(), PROPIA).estado()).isEqualTo(200);
        generica(login(p.correo(), "OtraClave555"));
    }

    @Test
    void bloqueoCompartido() {
        Pendiente p = conClave();
        for (int i = 0; i < 3; i++) generica(crearClaveInicial(p.correo(), "mala-mala-mal" + i, PROPIA));
        for (int i = 0; i < 2; i++) generica(login(p.correo(), "mala" + i));
        generica(crearClaveInicial(p.correo(), p.clave(), PROPIA));
        generica(login(p.correo(), p.clave()));
        generica(crearClaveInicial("nadie" + p.correo(), p.clave(), PROPIA));
    }

    @Test
    void limitePorIp() throws Exception {
        LimitadorSolicitudesIp limite = new LimitadorSolicitudesIp(
                new PropiedadesSeguridad.Auth(5, Duration.ofMinutes(15), 2), new ObjectMapper());
        for (String ruta : List.of("/api/v1/auth/clave-inicial", "/api/v1/auth/contrasena",
                "/api/v1/auth/recuperacion")) {
            int ultimo = 0;
            for (int i = 0; i < 3; i++) {
                MockHttpServletRequest req = new MockHttpServletRequest("POST", ruta);
                req.setRemoteAddr("203.0.113." + ruta.length());
                MockHttpServletResponse res = new MockHttpServletResponse();
                limite.doFilter(req, res, new MockFilterChain());
                ultimo = res.getStatus();
            }
            assertThat(ultimo).as(ruta).isEqualTo(429);
        }
    }

    // ---------- Enlace ----------

    @Test
    void contrasenaDesdeElEnlace() {
        Pendiente p = pendiente("CORREO");
        String token = correoPlataforma.ultimoToken(p.correo());
        assertThat(filas(CONTROL, "SELECT hash_token FROM auth.enlace_contrasena").toString()).doesNotContain(token);

        assertThat(conEnlace(token, "corta").estado()).isEqualTo(400);
        Respuesta r = conEnlace(token, PROPIA);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(204);
        assertThat(r.renovacion()).isNull();
        assertThat(login(p.correo(), PROPIA).estado()).isEqualTo(200);
        assertThat(filas(CONTROL, "SELECT correo_verificado AS v FROM auth.usuario WHERE correo = '" + p.correo() + "'")
                .get(0).get("v")).isEqualTo(true);

        noVigente(conEnlace(token, "OtraClave555"));
        noVigente(conEnlace("desconocido", "OtraClave555"));
        assertThat(login(p.correo(), PROPIA).estado()).isEqualTo(200);
    }

    private static void noVigente(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(410);
        assertThat(r.codigo()).isEqualTo("ENLACE_NO_VIGENTE");
    }

    @Test
    void enlaceVencidoOReemplazado() {
        Pendiente p = pendiente("CORREO");
        String primero = correoPlataforma.ultimoToken(p.correo());
        vencer(p.correo());
        noVigente(conEnlace(primero, PROPIA));

        String otro = "/api/v1/plataforma/empresas/" + p.empresa() + "/administrador/acceso";
        assertThat(post_(otro, tokenOperador(), null).estado()).isEqualTo(200);
        String segundo = correoPlataforma.ultimoToken(p.correo());
        assertThat(post_(otro, tokenOperador(), Map.of("entrega", "PANTALLA")).estado()).isEqualTo(200);
        noVigente(conEnlace(segundo, PROPIA));
    }

    @Test
    void elMismoEnlaceDosVecesALaVez() {
        Pendiente p = pendiente("CORREO");
        String token = correoPlataforma.ultimoToken(p.correo());
        List<Respuesta> r = conLaFilaRetenida("auth.usuario WHERE correo = '" + p.correo() + "'",
                () -> conEnlace(token, PROPIA), () -> conEnlace(token, "OtraClave555"));
        assertThat(r).extracting(Respuesta::estado).containsExactly(204, 410);
        assertThat(login(p.correo(), PROPIA).estado()).isEqualTo(200);
    }

    // ---------- Otros usos ----------

    @Test
    void registroPublicoConUnaClaveTemporal() {
        Pendiente p = conClave();
        Respuesta r = post_("/api/v1/registro", null, Map.of("ruc", nuevoRuc(), "razonSocial", "Otra", "rubro",
                "GENERAL", "correoContacto", "c@empresa.test", "administrador", Map.of("correo", p.correo(),
                "nombre", "Ana", "clave", p.clave()), "captchaToken", "ok"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("CLAVE_POR_CAMBIAR");
        assertThat(filas(CONTROL, "SELECT 1 FROM plataforma.trabajo_aprovisionamiento t JOIN auth.usuario u "
                + "ON u.id = t.administrador WHERE u.correo = '" + p.correo() + "'")).hasSize(1);
    }

    @Test
    void invitacionAceptadaConUnAccesoPendiente() {
        EmpresaPrueba otra = nuevaEmpresa();
        for (String entrega : List.of("PANTALLA", "CORREO")) {
            Pendiente p = pendiente(entrega);
            String enlace = "CORREO".equals(entrega) ? correoPlataforma.ultimoToken(p.correo()) : null;
            assertThat(post_("/api/v1/usuarios", otra.token(), Map.of("correo", p.correo(), "nombre", "Ana",
                    "roles", rolMinimo(otra.token()))).estado()).isEqualTo(201);
            assertThat(aceptarInvitacion(p.correo(), PROPIA).estado()).isEqualTo(200);
            assertThat(login(p.correo(), PROPIA).estado()).isEqualTo(200);
            if (enlace == null) {
                generica(login(p.correo(), p.clave()));
                generica(crearClaveInicial(p.correo(), p.clave(), "OtraClave555"));
            } else {
                noVigente(conEnlace(enlace, "OtraClave555"));
            }
        }
    }

    @Test
    void operadorInicialConUnAccesoPendiente() {
        String correo = "inicial" + UUID.randomUUID().toString().substring(0, 8) + "@plataforma.test";
        assertThat(post_("/api/v1/plataforma/operadores", tokenOperador(), Map.of("correo", correo, "nombre", "Inicial",
                "rol", "SOPORTE")).estado()).isEqualTo(201);
        String enlace = correoPlataforma.ultimoToken(correo);
        cuentas.asegurarOperador(correo, "ClaveConfigurada1");
        try {
            assertThat(login(correo, "ClaveConfigurada1").estado()).isEqualTo(200);
            noVigente(conEnlace(enlace, PROPIA));
        } finally {
            // Quedaría como otro ADMIN activo: desactivado, no cuenta para las pruebas del último administrador.
            sql(CONTROL, "UPDATE auth.usuario SET operador = false WHERE correo = '" + correo + "'");
        }
    }
}
