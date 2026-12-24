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
        put_("/api/v1/plataforma/parametros/CAPTCHA_OBLIGATORIO", tokenOperador(), Map.of("valor", "true"));
    }

    private void tope(String valor) {
        Respuesta r = put_("/api/v1/plataforma/parametros/REGISTROS_PUBLICOS_POR_DIA", tokenOperador(),
                Map.of("valor", valor));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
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
}
