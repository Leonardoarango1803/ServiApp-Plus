package pe.gestion.compartido.red;

import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Determina la dirección del cliente antes que cualquier otro filtro. Si la conexión viene de un proxy confiable
 * ({@code app.red.proxies-confiables}), toma de {@code X-Forwarded-For} la última dirección que no es un proxy
 * confiable; si no, la cabecera se ignora. La solicitud sigue con esa dirección en {@code getRemoteAddr()}, así que
 * los límites por IP, el captcha y la huella de los pedidos la usan sin cambios.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class FiltroDireccionCliente extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(FiltroDireccionCliente.class);
    static final String CABECERA = "X-Forwarded-For";
    /** Atributo de la solicitud que marca una conexión llegada desde un proxy confiable. */
    static final String ATRIBUTO_PROXY_CONFIABLE = FiltroDireccionCliente.class.getName() + ".proxyConfiable";

    private final List<DireccionIp.Red> proxies;
    private final AtomicBoolean avisado = new AtomicBoolean();

    public FiltroDireccionCliente(@Value("${app.red.proxies-confiables:}") String proxiesConfiables) {
        this.proxies = leer(proxiesConfiables);
        if (!proxies.isEmpty()) log.info("Proxies confiables configurados: {}", proxiesConfiables.strip());
    }

    static List<DireccionIp.Red> leer(String lista) {
        List<DireccionIp.Red> r = new ArrayList<>();
        if (lista == null) return r;
        for (String parte : lista.split(",")) {
            if (!parte.isBlank()) r.add(DireccionIp.Red.de(parte));
        }
        return List.copyOf(r);
    }

    private boolean confiable(String ip) {
        Optional<InetAddress> a = DireccionIp.literal(ip);
        return a.isPresent() && proxies.stream().anyMatch(p -> p.contiene(a.get()));
    }

    /** Si la conexión de la solicitud vino de un proxy confiable (lo decide este filtro, que corre antes). */
    public static boolean desdeProxyConfiable(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(ATRIBUTO_PROXY_CONFIABLE));
    }

    /** Dirección del cliente según la conexión y la cabecera reenviada. */
    String cliente(String conexion, List<String> reenviadas) {
        if (proxies.isEmpty() || !confiable(conexion)) return conexion;
        List<String> saltos = new ArrayList<>();
        for (String valor : reenviadas) {
            for (String parte : valor.split(",")) {
                if (!parte.isBlank()) saltos.add(parte.strip());
            }
        }
        for (int i = saltos.size() - 1; i >= 0; i--) {
            String salto = saltos.get(i);
            Optional<InetAddress> a = DireccionIp.literal(salto);
            if (a.isEmpty()) return conexion;
            if (!confiable(salto)) return a.get().getHostAddress();
        }
        return conexion;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        List<String> reenviadas = java.util.Collections.list(request.getHeaders(CABECERA));
        if (proxies.isEmpty()) {
            if (!reenviadas.isEmpty() && avisado.compareAndSet(false, true)) {
                log.warn("Llegan solicitudes con {} pero PROXIES_CONFIABLES está vacía: se usa la dirección de la "
                        + "conexión. Detrás de un proxy, configure PROXIES_CONFIABLES.", CABECERA);
            }
            chain.doFilter(request, response);
            return;
        }
        if (confiable(request.getRemoteAddr())) request.setAttribute(ATRIBUTO_PROXY_CONFIABLE, Boolean.TRUE);
        String ip = cliente(request.getRemoteAddr(), reenviadas);
        if (ip.equals(request.getRemoteAddr())) {
            chain.doFilter(request, response);
            return;
        }
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override
            public String getRemoteAddr() {
                return ip;
            }

            @Override
            public String getRemoteHost() {
                return ip;
            }
        }, response);
    }
}
