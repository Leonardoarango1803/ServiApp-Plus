package pe.gestion.compartido.red;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import pe.gestion.auth.seguridad.LimitadorSolicitudesIp;
import pe.gestion.auth.seguridad.PropiedadesSeguridad;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.tiendaweb.proteccion.LimitadorPublico;

/** Cambio corregir-hallazgos-medios-seguridad, tarea 1.3: dirección del cliente y agrupación IPv6. */
class DireccionClienteTest {

    /** Dirección que ve el resto de la aplicación después del filtro. */
    private static String vista(FiltroDireccionCliente filtro, String conexion, String... reenviadas) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/publico/tiendas/x/productos");
        req.setRemoteAddr(conexion);
        for (String r : reenviadas) req.addHeader("X-Forwarded-For", r);
        AtomicReference<String> vista = new AtomicReference<>();
        FilterChain fin = (rq, rs) -> vista.set(rq.getRemoteAddr());
        filtro.doFilter(req, new MockHttpServletResponse(), fin);
        return vista.get();
    }

    @Test
    void sinProxiesConfiablesLaCabeceraNoSeUsa() throws Exception {
        assertThat(vista(new FiltroDireccionCliente(""), "203.0.113.7", "198.51.100.1")).isEqualTo("203.0.113.7");
    }

    @Test
    void detrasDelProxyConfiableSeUsaLaCabecera() throws Exception {
        assertThat(vista(new FiltroDireccionCliente("10.0.0.0/8"), "10.0.0.5", "198.51.100.1"))
                .isEqualTo("198.51.100.1");
    }

    @Test
    void cabeceraFalsificadaPorElCliente() throws Exception {
        FiltroDireccionCliente f = new FiltroDireccionCliente("10.0.0.5");
        assertThat(vista(f, "10.0.0.5", "192.0.2.99, 198.51.100.1")).isEqualTo("198.51.100.1");
        // Varias cabeceras: también cuenta la última dirección que no es un proxy confiable.
        assertThat(vista(f, "10.0.0.5", "192.0.2.99", "198.51.100.1")).isEqualTo("198.51.100.1");
        // Una cabecera basura en el salto del cliente no le deja elegir dirección.
        assertThat(vista(f, "10.0.0.5", "cualquier-cosa")).isEqualTo("10.0.0.5");
    }

    @Test
    void conexionDirectaConCabecera() throws Exception {
        assertThat(vista(new FiltroDireccionCliente("10.0.0.5"), "203.0.113.7", "192.0.2.99"))
                .isEqualTo("203.0.113.7");
    }

    @Test
    void cadenaDeProxiesConfiables() throws Exception {
        FiltroDireccionCliente f = new FiltroDireccionCliente("10.0.0.0/8, 2001:db8:ffff::/48");
        assertThat(vista(f, "10.0.0.5", "198.51.100.1, 10.1.1.1")).isEqualTo("198.51.100.1");
        assertThat(vista(f, "2001:db8:ffff::1", "2001:db8:1:2::10")).isEqualTo("2001:db8:1:2:0:0:0:10");
    }

    @Test
    void listaDeProxiesInvalidaODemasiadoAmplia() {
        assertThatThrownBy(() -> new FiltroDireccionCliente("proxy.interno")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FiltroDireccionCliente("0.0.0.0/0")).hasMessageContaining("amplio");
        assertThatThrownBy(() -> new FiltroDireccionCliente("::/0")).hasMessageContaining("amplio");
        assertThatThrownBy(() -> new FiltroDireccionCliente("10.0.0.0/40")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void limitesSeparadosPorClienteDetrasDelProxyEnElInicioDeSesion() throws Exception {
        FiltroDireccionCliente f = new FiltroDireccionCliente("10.0.0.5");
        LimitadorSolicitudesIp limitador = new LimitadorSolicitudesIp(
                new PropiedadesSeguridad.Auth(5, Duration.ofMinutes(15), 2), new ObjectMapper());
        assertThat(login(f, limitador, "198.51.100.1")).isEqualTo(200);
        assertThat(login(f, limitador, "198.51.100.1")).isEqualTo(200);
        assertThat(login(f, limitador, "198.51.100.1")).isEqualTo(429);
        assertThat(login(f, limitador, "198.51.100.2")).isEqualTo(200);
    }

    private static int login(FiltroDireccionCliente f, LimitadorSolicitudesIp limitador, String cliente)
            throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/sesiones");
        req.setRemoteAddr("10.0.0.5");
        req.addHeader("X-Forwarded-For", cliente);
        MockHttpServletResponse res = new MockHttpServletResponse();
        f.doFilter(req, res, (rq, rs) -> limitador.doFilter(rq, rs, (a, b) -> {}));
        return res.getStatus() == 0 ? 200 : res.getStatus();
    }

    private static LimitadorPublico limitadorPublico(int consultas) {
        Parametros p = org.mockito.Mockito.mock(Parametros.class, org.mockito.Mockito.CALLS_REAL_METHODS);
        org.mockito.Mockito.doAnswer(i -> Optional.of(String.valueOf(
                LimitadorPublico.CONSULTAS_MINUTO.equals(i.getArgument(0)) ? consultas : 5)))
                .when(p).valor(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
        return new LimitadorPublico(p);
    }

    private static boolean consulta(LimitadorPublico l, FiltroDireccionCliente f, String conexion, String... xff)
            throws Exception {
        String ip = vista(f, conexion, xff);
        try {
            l.consulta(ip);
            return true;
        } catch (ErrorNegocio e) {
            assertThat(e.codigo()).isEqualTo("DEMASIADAS_SOLICITUDES");
            return false;
        }
    }

    @Test
    void visitantesDistintosDetrasDelProxyEnElCatalogo() throws Exception {
        FiltroDireccionCliente f = new FiltroDireccionCliente("10.0.0.5");
        LimitadorPublico l = limitadorPublico(2);
        assertThat(consulta(l, f, "10.0.0.5", "198.51.100.1")).isTrue();
        assertThat(consulta(l, f, "10.0.0.5", "198.51.100.1")).isTrue();
        assertThat(consulta(l, f, "10.0.0.5", "198.51.100.1")).isFalse();
        assertThat(consulta(l, f, "10.0.0.5", "198.51.100.2")).isTrue();
    }

    @Test
    void ipv6SeCuentaPorPrefijo64() throws Exception {
        FiltroDireccionCliente directo = new FiltroDireccionCliente("");
        LimitadorPublico l = limitadorPublico(2);
        assertThat(consulta(l, directo, "2001:db8:1:2::10")).isTrue();
        assertThat(consulta(l, directo, "2001:db8:1:2::10")).isTrue();
        assertThat(consulta(l, directo, "2001:db8:1:2::11")).isFalse();
        assertThat(consulta(l, directo, "2001:db8:1:3::10")).isTrue();
        // Las IPv4 se cuentan una por una.
        assertThat(DireccionIp.clave("192.0.2.1")).isNotEqualTo(DireccionIp.clave("192.0.2.2"));
        assertThat(DireccionIp.clave("2001:db8:1:2::10")).isEqualTo(DireccionIp.clave("2001:DB8:1:2:ffff::1"));
    }

    @Test
    void pedidosDesdeElMismoPrefijoIpv6() {
        LimitadorPublico l = limitadorPublico(120);
        UUID empresa = UUID.randomUUID();
        for (int i = 1; i <= 5; i++) l.pedido(empresa, "2001:db8:9:9::" + i);
        assertThatThrownBy(() -> l.pedido(empresa, "2001:db8:9:9::99"))
                .isInstanceOfSatisfying(ErrorNegocio.class,
                        e -> assertThat(e.codigo()).isEqualTo("DEMASIADAS_SOLICITUDES"));
    }
}
