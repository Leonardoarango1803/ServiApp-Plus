package pe.gestion.compartido.red;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Identificador de cada solicitud. Corre justo después de {@link FiltroDireccionCliente}: toma {@code X-Request-Id}
 * solo si la conexión viene de un proxy confiable y el valor tiene entre 8 y 64 letras, números o guiones; si no,
 * genera un UUID. Lo deja en el MDC ({@value #MDC_SOLICITUD}), en la cabecera {@value #CABECERA_RESPUESTA} y en un
 * atributo de la solicitud, y lo quita del MDC al terminar. También corre en el despacho de error, con el mismo id.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 6)
public class FiltroIdSolicitud extends OncePerRequestFilter {

    /** Clave del MDC con el identificador de la solicitud. */
    public static final String MDC_SOLICITUD = "solicitud";
    /** Cabecera de la respuesta con el identificador. */
    public static final String CABECERA_RESPUESTA = "X-Id-Solicitud";
    /** Cabecera que puede enviar un proxy confiable con su propio identificador. */
    static final String CABECERA_ENTRANTE = "X-Request-Id";
    static final String ATRIBUTO = FiltroIdSolicitud.class.getName() + ".id";
    private static final Pattern VALIDO = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

    /** Identificador de la solicitud en curso: del MDC o, fuera del filtro, del atributo de la solicitud. */
    public static Optional<String> actual() {
        String id = MDC.get(MDC_SOLICITUD);
        if (id == null && RequestContextHolder.getRequestAttributes() instanceof RequestAttributes a
                && a.getAttribute(ATRIBUTO, RequestAttributes.SCOPE_REQUEST) instanceof String s) {
            id = s;
        }
        return Optional.ofNullable(id);
    }

    /** Identificador asignado a la solicitud, si ya pasó por este filtro. */
    public static Optional<String> de(HttpServletRequest request) {
        return Optional.ofNullable(request.getAttribute(ATRIBUTO) instanceof String s ? s : null);
    }

    static String elegir(HttpServletRequest request) {
        String entrante = request.getHeader(CABECERA_ENTRANTE);
        if (entrante != null && FiltroDireccionCliente.desdeProxyConfiable(request)
                && VALIDO.matcher(entrante).matches()) {
            return entrante;
        }
        return UUID.randomUUID().toString();
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String id = de(request).orElse(null);
        if (id == null) {
            id = elegir(request);
            request.setAttribute(ATRIBUTO, id);
        }
        if (!response.isCommitted()) {
            response.setHeader(CABECERA_RESPUESTA, id);
        }
        String anterior = MDC.get(MDC_SOLICITUD);
        MDC.put(MDC_SOLICITUD, id);
        try {
            chain.doFilter(request, response);
        } finally {
            if (anterior == null) MDC.remove(MDC_SOLICITUD);
            else MDC.put(MDC_SOLICITUD, anterior);
        }
    }
}
