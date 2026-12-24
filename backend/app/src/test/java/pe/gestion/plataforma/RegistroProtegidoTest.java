package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

import pe.gestion.soporte.CanalesDePrueba;

/** Cambio corregir-hallazgos-medios-seguridad, tarea 4.5: captcha y tope diario del registro público. */
class RegistroProtegidoTest extends PruebaBackoffice {

    @Autowired CanalesDePrueba.CaptchaDePrueba captcha;

    @AfterEach
    void restaurar() {
        captcha.configurado.set(true);
        tope(TOPE_REGISTROS_PRUEBAS);
        // La API invalida la caché de parámetros; el valor de la suite pasa el máximo y va por SQL.
        topePorFuente("50");
        restaurarTopePorFuente();
        put_("/api/v1/plataforma/parametros/CAPTCHA_OBLIGATORIO", tokenOperador(), Map.of("valor", "true"));
    }

    private void tope(String valor) {
        Respuesta r = put_("/api/v1/plataforma/parametros/REGISTROS_PUBLICOS_POR_DIA", tokenOperador(),
                Map.of("valor", valor));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    }

    private void topePorFuente(String valor) {
        Respuesta r = put_("/api/v1/plataforma/parametros/REGISTROS_PUBLICOS_POR_FUENTE_DIA", tokenOperador(),
                Map.of("valor", valor));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    }

    /** Una IP de documentación distinta en cada llamada (198.18.0.0/15, red de pruebas). */
    private static String nuevaIp() {
        int n = IPS.incrementAndGet();
        return "198." + (18 + (n >> 16 & 1)) + "." + (n >> 8 & 0xff) + "." + (n & 0xff);
    }

    private static final java.util.concurrent.atomic.AtomicInteger IPS =
            new java.util.concurrent.atomic.AtomicInteger((int) (System.nanoTime() & 0xffff));

    /** Registro público desde la IP dada. */
    private Respuesta desde(String ip, String ruc, String correo) {
        return ejecutar(post("/api/v1/registro").with(req -> { req.setRemoteAddr(ip); return req; }), null,
                solicitudRegistro(ruc, "GENERAL", correo));
    }

    private String correoNuevo() {
        return "f" + nuevoRuc() + "@empresa.test";
    }

    private void registradas(String ip, int cuantas) {
        for (int i = 0; i < cuantas; i++) {
            Respuesta r = desde(ip, nuevoRuc(), correoNuevo());
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        }
    }

    private void rechazada(Respuesta r, String ruc) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(429);
        assertThat(r.codigo()).isEqualTo("DEMASIADOS_REGISTROS");
        assertThat(filas(CONTROL, "SELECT 1 FROM plataforma.empresa WHERE ruc = '" + ruc + "'")).isEmpty();
    }

    private Map<String, Object> huellas(String ruc) {
        return filas(CONTROL, "SELECT huella_ip_registro AS ip, huella_correo_registro AS correo "
                + "FROM plataforma.empresa WHERE ruc = '" + ruc + "'").get(0);
    }

    private long registrosPublicos() {
        return ((Number) filas(CONTROL, "SELECT count(*) AS n FROM plataforma.empresa WHERE origen = 'REGISTRO' "
                + "AND creado_en > now() - interval '24 hours'").get(0).get("n")).longValue();
    }

    private Map<String, Object> solicitud(String ruc, Object captchaToken) {
        Map<String, Object> s = new HashMap<>(solicitudRegistro(ruc, "GENERAL", "r" + ruc + "@empresa.test"));
        if (captchaToken == null) s.remove("captchaToken"); else s.put("captchaToken", captchaToken);
        return s;
    }

    private void nadaCreado(String ruc) {
        assertThat(filas(CONTROL, "SELECT 1 FROM plataforma.empresa WHERE ruc = '" + ruc + "'")).isEmpty();
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.usuario WHERE correo = 'r" + ruc + "@empresa.test'")).isEmpty();
    }

    @Test
    void registroSinCaptchaOInvalido() {
        String ruc = nuevoRuc();
        Respuesta sin = post_("/api/v1/registro", null, solicitud(ruc, null));
        assertThat(sin.estado()).isEqualTo(400);
        assertThat(sin.codigo()).isEqualTo("CAPTCHA_INVALIDO");
        Respuesta malo = post_("/api/v1/registro", null, solicitud(ruc, "falso"));
        assertThat(malo.codigo()).isEqualTo("CAPTCHA_INVALIDO");
        nadaCreado(ruc);
        assertThat(filas(CONTROL, "SELECT 1 FROM plataforma.trabajo_aprovisionamiento t JOIN plataforma.empresa e "
                + "ON e.id = t.empresa_id WHERE e.ruc = '" + ruc + "'")).isEmpty();
    }

    @Test
    void verificadorCaido() {
        String ruc = nuevoRuc();
        Respuesta r = post_("/api/v1/registro", null, solicitud(ruc, "caido"));
        assertThat(r.estado()).isEqualTo(503);
        assertThat(r.codigo()).isEqualTo("CAPTCHA_NO_DISPONIBLE");
        nadaCreado(ruc);
    }

    @Test
    void captchaSinConfigurar() {
        captcha.configurado.set(false);
        String ruc = nuevoRuc();
        Respuesta r = post_("/api/v1/registro", null, solicitud(ruc, null));
        assertThat(r.estado()).isEqualTo(503);
        assertThat(r.codigo()).isEqualTo("CAPTCHA_NO_CONFIGURADO");
        nadaCreado(ruc);

        // Entorno de desarrollo: sin clave y con CAPTCHA_OBLIGATORIO falso, el registro se acepta.
        assertThat(put_("/api/v1/plataforma/parametros/CAPTCHA_OBLIGATORIO", tokenOperador(),
                Map.of("valor", "false")).estado()).isEqualTo(200);
        Respuesta ok = post_("/api/v1/registro", null, solicitud(ruc, null));
        assertThat(ok.estado()).as(ok.cuerpo().toString()).isEqualTo(202);
        assertThat(ok.texto("estado")).isEqualTo("EN_PROCESO");
    }

    @Test
    void clavePublicaParaElFormulario() {
        assertThat(get_("/api/v1/registro/configuracion", null).texto("captchaClavePublica"))
                .isEqualTo("clave-publica-prueba");
        captcha.configurado.set(false);
        assertThat(get_("/api/v1/registro/configuracion", null).texto("captchaClavePublica")).isEmpty();
    }

    @Test
    void topeDiarioAlcanzado() throws Exception {
        tope(String.valueOf(registrosPublicos()));
        String ruc = nuevoRuc();
        MockHttpServletResponse r = mvc.perform(post("/api/v1/registro").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(solicitud(ruc, "ok")))).andReturn().getResponse();
        assertThat(r.getStatus()).isEqualTo(429);
        assertThat(r.getContentAsString()).contains("DEMASIADOS_REGISTROS");
        assertThat(r.getHeader("Retry-After")).isNotBlank();
        nadaCreado(ruc);
    }

    @Test
    void registrosEnParaleloCercaDelTope() throws Exception {
        tope(String.valueOf(registrosPublicos() + 2));
        ExecutorService hilos = Executors.newFixedThreadPool(10);
        try {
            List<Callable<Integer>> tareas = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                Map<String, Object> s = solicitud(nuevoRuc(), "ok");
                tareas.add(() -> mvc.perform(post("/api/v1/registro").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(s))).andReturn().getResponse().getStatus());
            }
            List<Integer> estados = new ArrayList<>();
            for (Future<Integer> f : hilos.invokeAll(tareas)) estados.add(f.get());
            assertThat(estados).filteredOn(e -> e == 202).hasSize(2);
            assertThat(estados).filteredOn(e -> e == 429).hasSize(8);
        } finally {
            hilos.shutdown();
        }
    }

    @Test
    void registroDesdeLaPlataformaNoCuenta() {
        long antes = registrosPublicos();
        tope(String.valueOf(antes));
        String ruc = nuevoRuc();
        Map<String, Object> empresa = new HashMap<>(solicitudRegistro(ruc, "GENERAL", "p" + ruc + "@empresa.test"));
        empresa.remove("captchaToken");
        OperadorPrueba ventas = operador("VENTAS");
        Respuesta r = post_("/api/v1/plataforma/empresas", ventas.token(), Map.of("empresa", empresa,
                "plan", "BASICO", "prioritaria", false));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        assertThat(registrosPublicos()).isEqualTo(antes);
        assertThat(filas(CONTROL, "SELECT origen FROM plataforma.empresa WHERE ruc = '" + ruc + "'").get(0)
                .get("origen")).isEqualTo("PLATAFORMA");
    }

    // Cambio limite-registro-por-fuente.

    @Test
    void mismaIpEnElTope() throws Exception {
        topePorFuente("3");
        String ip = nuevaIp();
        registradas(ip, 3);
        String ruc = nuevoRuc();
        MockHttpServletResponse r = mvc.perform(post("/api/v1/registro").with(req -> { req.setRemoteAddr(ip); return req; })
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(solicitudRegistro(ruc, "GENERAL", correoNuevo()))))
                .andReturn().getResponse();
        assertThat(r.getStatus()).isEqualTo(429);
        assertThat(r.getContentAsString()).contains("DEMASIADOS_REGISTROS");
        assertThat(r.getHeader("Retry-After")).isNotBlank();
        nadaCreado(ruc);
    }

    @Test
    void mismoCorreoDesdeOtraIp() {
        topePorFuente("3");
        String correo = "dueno" + nuevoRuc() + "@tienda.test";
        for (int i = 0; i < 3; i++) {
            Respuesta r = desde(nuevaIp(), nuevoRuc(), correo);
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        }
        String ruc = nuevoRuc();
        rechazada(desde(nuevaIp(), ruc, correo.toUpperCase()), ruc);
    }

    @Test
    void otraFuenteSigueRegistrando() {
        topePorFuente("3");
        String ip = nuevaIp();
        registradas(ip, 3);
        String bloqueada = nuevoRuc();
        rechazada(desde(ip, bloqueada, correoNuevo()), bloqueada);
        Respuesta otra = desde(nuevaIp(), nuevoRuc(), correoNuevo());
        assertThat(otra.estado()).as(otra.cuerpo().toString()).isEqualTo(202);
    }

    @Test
    void ipv6DeLaMismaRed() {
        topePorFuente("3");
        int n = IPS.incrementAndGet() & 0xffff;
        String red = "2001:db8:" + Integer.toHexString(n) + ":2::";
        for (int i = 1; i <= 3; i++) {
            Respuesta r = desde(red + Integer.toHexString(0x10 + i), nuevoRuc(), correoNuevo());
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        }
        String ruc = nuevoRuc();
        rechazada(desde(red + "99", ruc, correoNuevo()), ruc);
    }

    @Test
    void registrosEnParaleloDeUnaMismaFuente() throws Exception {
        topePorFuente("3");
        String ip = nuevaIp();
        registradas(ip, 2);
        ExecutorService hilos = Executors.newFixedThreadPool(5);
        try {
            List<Callable<Integer>> tareas = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                String ruc = nuevoRuc();
                String correo = correoNuevo();
                tareas.add(() -> desde(ip, ruc, correo).estado());
            }
            List<Integer> estados = new ArrayList<>();
            for (Future<Integer> f : hilos.invokeAll(tareas)) estados.add(f.get());
            assertThat(estados).filteredOn(e -> e == 202).hasSize(1);
            assertThat(estados).filteredOn(e -> e == 429).hasSize(4);
        } finally {
            hilos.shutdown();
        }
    }

    @Test
    void huellasAntiguasSeBorran() {
        String vieja = nuevoRuc();
        assertThat(desde(nuevaIp(), vieja, correoNuevo()).estado()).isEqualTo(202);
        assertThat(huellas(vieja).get("ip")).isNotNull();
        assertThat(huellas(vieja).get("correo")).isNotNull();
        sql(CONTROL, "UPDATE plataforma.empresa SET creado_en = now() - interval '25 hours' WHERE ruc = '"
                + vieja + "'");
        String nueva = nuevoRuc();
        assertThat(desde(nuevaIp(), nueva, correoNuevo()).estado()).isEqualTo(202);
        assertThat(huellas(vieja).get("ip")).isNull();
        assertThat(huellas(vieja).get("correo")).isNull();
        assertThat(String.valueOf(huellas(nueva).get("ip"))).hasSize(64).doesNotContain(".");
    }

    @Test
    void registroDesdeLaPlataformaSinHuellas() {
        topePorFuente("1");
        String ip = nuevaIp();
        registradas(ip, 1);
        String ruc = nuevoRuc();
        Map<String, Object> empresa = new HashMap<>(solicitudRegistro(ruc, "GENERAL", "p" + ruc + "@empresa.test"));
        empresa.remove("captchaToken");
        OperadorPrueba ventas = operador("VENTAS");
        Respuesta r = ejecutar(post("/api/v1/plataforma/empresas").with(req -> { req.setRemoteAddr(ip); return req; }),
                ventas.token(), Map.of("empresa", empresa, "plan", "BASICO", "prioritaria", false));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        assertThat(huellas(ruc).get("ip")).isNull();
        assertThat(huellas(ruc).get("correo")).isNull();
    }
}
