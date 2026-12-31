package pe.gestion.auth.seguridad;

import java.io.IOException;
import java.time.Duration;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pe.gestion.compartido.error.RespuestaProblema;

/**
 * Limita la tasa de solicitudes por IP en las rutas públicas de cuentas: autenticación (incluidas la consulta y la aceptación de
 * invitaciones) y registro de empresas. Decide sobre la ruta decodificada y saneada, la misma que resuelve el
 * enrutador, para que una ruta codificada con {@code %xx} no lo evite.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class LimitadorSolicitudesIp extends OncePerRequestFilter {

    private final int porMinuto;
    private final ObjectMapper mapper;
    private final Cache<String, Bucket> cubetas = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(10))
            .maximumSize(100_000)
            .build();

    public LimitadorSolicitudesIp(PropiedadesSeguridad.Auth propiedades, ObjectMapper mapper) {
        this.porMinuto = propiedades.solicitudesPorMinutoIp();
        this.mapper = mapper;
    }

    /** Intenta consumir una solicitud para la IP; devuelve false si superó el límite. */
    public boolean permitir(String ip) {
        Bucket cubeta = cubetas.get(pe.gestion.compartido.red.DireccionIp.clave(ip), k -> Bucket.builder()
                .addLimit(l -> l.capacity(porMinuto).refillGreedy(porMinuto, Duration.ofMinutes(1)))
                .build());
        return cubeta.tryConsume(1);
    }

    private static final UrlPathHelper RUTAS = new UrlPathHelper();

    /** Ruta dentro de la aplicación, decodificada, sin contenido tras {@code ;} y sin barras dobles. */
    static String rutaNormalizada(HttpServletRequest request) {
        return RUTAS.getPathWithinApplication(request);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String ruta = rutaNormalizada(request);
        boolean registro = "POST".equalsIgnoreCase(request.getMethod()) && ruta.equals("/api/v1/registro");
        return !(ruta.startsWith("/api/v1/auth/") || registro);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!permitir(request.getRemoteAddr())) {
            RespuestaProblema.escribir(response, mapper, HttpStatus.TOO_MANY_REQUESTS, "DEMASIADAS_SOLICITUDES",
                    "Demasiadas solicitudes desde esta dirección; intente en un minuto");
            return;
        }
        chain.doFilter(request, response);
    }
}
