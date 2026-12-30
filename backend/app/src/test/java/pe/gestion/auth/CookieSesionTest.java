package pe.gestion.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import jakarta.servlet.http.Cookie;
import pe.gestion.auth.servicio.EmisorTokens;
import pe.gestion.soporte.PruebaIntegracion;

/** Cambio entrar-a-la-aplicacion (issue #22): el token de renovación en la cookie y de un solo uso. */
class CookieSesionTest extends PruebaIntegracion {

    private static final String RUTA = "/api/v1/auth/sesiones";

    private MockHttpServletResponse enviar(MockHttpServletRequestBuilder p, Object cuerpo) throws Exception {
        if (cuerpo != null) p.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(cuerpo));
        return mvc.perform(p).andReturn().getResponse();
    }

    private static void entregaCookie(MockHttpServletResponse r) throws Exception {
        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(r.getHeaders("Set-Cookie")).singleElement().asString().startsWith(COOKIE_SESION + "=")
                .contains("Path=" + RUTA, "Max-Age=604800", "; Secure", "; HttpOnly", "SameSite=Strict")
                .doesNotContain("Domain");
        String token = r.getCookie(COOKIE_SESION).getValue();
        assertThat(token).hasSizeGreaterThan(30);
        assertThat(r.getContentAsString()).doesNotContain(token).doesNotContain("tokenRenovacion");
    }

    private static void borraCookie(MockHttpServletResponse r) {
        assertThat(r.getHeaders("Set-Cookie")).singleElement().asString().startsWith(COOKIE_SESION + "=;")
                .contains("Path=" + RUTA, "Max-Age=0", "; HttpOnly", "SameSite=Strict");
    }

    @Test
    void elTokenDeRenovacionViajaSoloEnLaCookie() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        MockHttpServletResponse entrada = enviar(post(RUTA), Map.of("correo", e.adminCorreo(), "clave", CLAVE));
        entregaCookie(entrada);
        String acceso = mapper.readTree(entrada.getContentAsString()).path("tokenAcceso").asText();
        MockHttpServletResponse eleccion = enviar(put(RUTA + "/actual/empresa")
                .cookie(new Cookie(COOKIE_SESION, entrada.getCookie(COOKIE_SESION).getValue()))
                .header("Authorization", "Bearer " + acceso), Map.of("empresaId", e.id()));
        entregaCookie(eleccion);
        Cookie cookie = new Cookie(COOKIE_SESION, eleccion.getCookie(COOKIE_SESION).getValue());
        entregaCookie(enviar(post(RUTA + "/renovacion").cookie(cookie), null));

        MockHttpServletResponse usada = enviar(post(RUTA + "/renovacion").cookie(cookie), null);
        assertThat(usada.getStatus()).isEqualTo(401);
        borraCookie(usada);
        MockHttpServletResponse salida = enviar(post(RUTA + "/cierre").cookie(cookie), null);
        assertThat(salida.getStatus()).isEqualTo(204);
        borraCookie(salida);
    }

    @Test
    void sinCookieNoSeRenuevaAunqueElTokenVengaEnElCuerpo() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String token = login(e.adminCorreo(), CLAVE).renovacion();
        assertThat(enviar(post(RUTA + "/renovacion"), Map.of("tokenRenovacion", token)).getStatus()).isEqualTo(401);
        assertThat(enviar(post(RUTA + "/renovacion"), null).getStatus()).isEqualTo(401);
        assertThat(enviar(post(RUTA + "/cierre"), null).getStatus()).isEqualTo(204);
        assertThat(renovar(token).estado()).as("sigue sin usar").isEqualTo(200);
    }

    @Test
    void unaClaveEquivocadaNoEntregaCookie() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        MockHttpServletResponse r = enviar(post(RUTA), Map.of("correo", e.adminCorreo(), "clave", "otraClave123"));
        assertThat(r.getStatus()).isEqualTo(401);
        assertThat(r.getHeaders("Set-Cookie")).isEmpty();
    }

    @Test
    void elTokenDeAccesoSoloNoAbreOtraSesion() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta entrada = login(e.adminCorreo(), CLAVE);
        Map<String, Object> empresa = Map.of("empresaId", e.id());
        assertThat(put_(RUTA + "/actual/empresa", entrada.texto("tokenAcceso"), empresa).estado()).isEqualTo(401);

        // Tampoco con la cookie de otra persona, que sigue sirviendo a su dueña.
        Respuesta otra = login(nuevaEmpresa().adminCorreo(), CLAVE);
        assertThat(elegirEmpresa(new Respuesta(200, entrada.cuerpo(), otra.renovacion()), e.id()).estado())
                .isEqualTo(401);
        assertThat(renovar(otra.renovacion()).estado()).isEqualTo(200);

        assertThat(elegirEmpresa(entrada, e.id()).estado()).isEqualTo(200);
    }

    @Test
    void salirCierraTambienLaSesionConLaQueSeEligioLaEmpresa() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta entrada = login(e.adminCorreo(), CLAVE);
        Respuesta conEmpresa = elegirEmpresa(entrada, e.id());
        cerrarSesion(conEmpresa.renovacion());
        assertThat(elegirEmpresa(conEmpresa, e.id()).estado()).isEqualTo(401);
        assertThat(renovar(entrada.renovacion()).estado()).isEqualTo(401);
    }

    @Test
    void elegirDosVecesConLaMismaCookieCierraLaSesion() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta entrada = login(e.adminCorreo(), CLAVE);
        Respuesta conEmpresa = elegirEmpresa(entrada, e.id());
        assertThat(elegirEmpresa(entrada, e.id()).codigo()).isEqualTo("TOKEN_REUTILIZADO");
        assertThat(renovar(conEmpresa.renovacion()).estado()).isEqualTo(401);
    }

    @Test
    void trasPonerUnaClaveNuevaLaSesionAnteriorNoEligeEmpresa() {
        // Alguien registró una empresa con un correo ajeno; su dueña acepta después una invitación con clave propia.
        EmpresaPrueba ajena = nuevaEmpresa();
        EmpresaPrueba propia = nuevaEmpresa();
        Respuesta anterior = login(ajena.adminCorreo(), CLAVE);
        assertThat(post_("/api/v1/usuarios", propia.token(), Map.of("correo", ajena.adminCorreo(), "nombre", "Ana",
                "roles", rolMinimo(propia.token()))).estado()).isEqualTo(201);
        assertThat(aceptarInvitacion(ajena.adminCorreo(), "ClaveNueva2026").estado()).isEqualTo(200);
        assertThat(elegirEmpresa(anterior, propia.id()).estado()).isEqualTo(401);
        assertThat(elegirEmpresa(anterior, ajena.id()).estado()).isEqualTo(401);
        assertThat(elegirEmpresa(login(ajena.adminCorreo(), "ClaveNueva2026"), propia.id()).estado()).isEqualTo(200);
    }

    @Test
    void entrarCierraLaSesionQueReemplazaSoloSiLaClaveEsCorrecta() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String anterior = login(e.adminCorreo(), CLAVE).renovacion();
        Cookie cookie = new Cookie(COOKIE_SESION, anterior);
        assertThat(enviar(post(RUTA).cookie(cookie), Map.of("correo", e.adminCorreo(), "clave", "otraClave123"))
                .getStatus()).isEqualTo(401);
        String renovada = renovar(anterior).renovacion();
        MockHttpServletResponse r = enviar(post(RUTA).cookie(new Cookie(COOKIE_SESION, renovada)),
                Map.of("correo", nuevaEmpresa().adminCorreo(), "clave", CLAVE));
        entregaCookie(r);
        assertThat(renovar(renovada).estado()).isEqualTo(401);
        assertThat(renovar(r.getCookie(COOKIE_SESION).getValue()).estado()).isEqualTo(200);
    }

    @Test
    void otraPaginaDelMismoSitioNoRenuevaNiCierra() throws Exception {
        String token = login(nuevaEmpresa().adminCorreo(), CLAVE).renovacion();
        Cookie cookie = new Cookie(COOKIE_SESION, token);
        for (String ruta : List.of("/renovacion", "/cierre")) {
            MockHttpServletResponse r = enviar(post(RUTA + ruta).cookie(cookie).header("Sec-Fetch-Site", "same-site"),
                    null);
            assertThat(r.getStatus()).isEqualTo(403);
            assertThat(r.getHeaders("Set-Cookie")).isEmpty();
        }
        entregaCookie(enviar(post(RUTA + "/renovacion").cookie(cookie).header("Sec-Fetch-Site", "same-origin"), null));
    }

    @Test
    void dosRenovacionesALaVezAceptanALoSumoUna() throws Exception {
        String token = login(nuevaEmpresa().adminCorreo(), CLAVE).renovacion();
        List<Respuesta> r = conElTokenRetenido(token, () -> renovar(token), () -> renovar(token));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 401);
        assertThat(renovar(r.get(0).renovacion()).estado()).as("se cierran las sesiones derivadas").isEqualTo(401);
    }

    @Test
    void cerrarMientrasSeRenuevaNoDejaNingunaSesion() throws Exception {
        String token = login(nuevaEmpresa().adminCorreo(), CLAVE).renovacion();
        List<Respuesta> r = conElTokenRetenido(token, () -> renovar(token), () -> cerrarSesion(token));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 204);
        assertThat(renovar(r.get(0).renovacion()).estado()).isEqualTo(401);
    }

    /** Lanza las operaciones mientras otra conexión retiene la fila del token: cada una empieza con la otra esperando. */
    @SafeVarargs
    private List<Respuesta> conElTokenRetenido(String token, Supplier<Respuesta>... operaciones) throws Exception {
        try (Connection c = DriverManager.getConnection(urlBase(CONTROL), "postgres", "");
             var st = c.createStatement()) {
            c.setAutoCommit(false);
            st.execute("SELECT 1 FROM auth.token_renovacion WHERE hash = '" + EmisorTokens.hash(token) + "' FOR UPDATE");
            List<CompletableFuture<Respuesta>> enCurso = new ArrayList<>();
            for (Supplier<Respuesta> operacion : operaciones) {
                enCurso.add(CompletableFuture.supplyAsync(operacion));
                int esperan = 0;
                for (int i = 0; i < 100 && esperan < enCurso.size(); i++) {
                    TimeUnit.MILLISECONDS.sleep(100);
                    st.execute("SELECT pg_stat_clear_snapshot()");
                    try (var rs = st.executeQuery("SELECT count(*) FROM pg_stat_activity WHERE datname = "
                            + "current_database() AND wait_event_type = 'Lock'")) {
                        rs.next();
                        esperan = rs.getInt(1);
                    }
                }
                assertThat(esperan).as("la operación " + enCurso.size() + " espera").isEqualTo(enCurso.size());
            }
            c.commit();
            List<Respuesta> r = new ArrayList<>();
            for (var x : enCurso) r.add(x.get(30, TimeUnit.SECONDS));
            return r;
        }
    }
}
