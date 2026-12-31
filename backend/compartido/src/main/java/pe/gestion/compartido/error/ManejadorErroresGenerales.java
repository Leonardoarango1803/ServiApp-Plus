package pe.gestion.compartido.error;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.boot.web.servlet.error.DefaultErrorAttributes;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.util.DisconnectedClientHelper;

import jakarta.servlet.http.HttpServletRequest;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.compartido.red.FiltroIdSolicitud;

/**
 * Errores que no atiende {@link ManejadorErrores}, que va primero:
 * <ul>
 *   <li>las excepciones estándar de Spring MVC (método no permitido, tipo de contenido, etc.), como RFC 7807 y con el
 *   {@code idSolicitud};</li>
 *   <li>una operación cancelada por esperar a otra (409 {@code OPERACION_OCUPADA}) o sin conexión libre de la empresa
 *   (503 {@code EMPRESA_OCUPADA}): se puede reintentar;</li>
 *   <li>cualquier otra excepción inesperada: se registra en el log dentro de la solicitud (con su id, empresa y
 *   usuario en el MDC) y responde 500 {@code ERROR_INTERNO} sin detalles internos.</li>
 * </ul>
 * Reemplaza al manejador de {@code spring.mvc.problemdetails}, que hace lo mismo sin el id.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class ManejadorErroresGenerales extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErroresGenerales.class);

    /** Segundos de {@code Retry-After} cuando la empresa está ocupada. */
    private static final String REINTENTO_SEGUNDOS = "5";

    @Override
    protected ResponseEntity<Object> createResponseEntity(@Nullable Object body, HttpHeaders headers,
                                                          HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail p) {
            FiltroIdSolicitud.actual().ifPresent(id -> p.setProperty(ManejadorErrores.ID_SOLICITUD, id));
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    /** Error inesperado: 500 sin detalles. Lo que resuelve Spring (seguridad, estados anotados, cliente que se fue) sigue su curso. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> inesperado(Exception e, HttpServletRequest request) throws Exception {
        if (e instanceof ErrorResponse || e instanceof AuthenticationException || e instanceof AccessDeniedException
                || AnnotatedElementUtils.hasAnnotation(e.getClass(), ResponseStatus.class)
                || DisconnectedClientHelper.isClientDisconnectedException(e)) {
            throw e;
        }
        if (EsperaBloqueos.ocupado(e)) {
            log.warn("Operación cancelada por esperar a otra en {} {}", request.getMethod(), ruta(request));
            return reintentable(HttpStatus.CONFLICT, "OPERACION_OCUPADA",
                    "Otra operación está usando estos datos. Vuelva a intentarlo en unos segundos");
        }
        if (EsperaBloqueos.sinConexionLibre(e)) {
            log.warn("Sin conexiones libres de la empresa en {} {}", request.getMethod(), ruta(request));
            return reintentable(HttpStatus.SERVICE_UNAVAILABLE, "EMPRESA_OCUPADA",
                    "Hay muchas operaciones en curso. Vuelva a intentarlo en unos segundos");
        }
        log.error("Error inesperado en {} {}", request.getMethod(), ruta(request), e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ManejadorErrores.problema(
                HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO",
                "Ocurrió un error inesperado; si persiste, informe a soporte el idSolicitud"));
    }

    private static ResponseEntity<ProblemDetail> reintentable(HttpStatus estado, String codigo, String mensaje) {
        return ResponseEntity.status(estado).header(HttpHeaders.RETRY_AFTER, REINTENTO_SEGUNDOS)
                .body(ManejadorErrores.problema(estado, codigo, mensaje));
    }

    /**
     * Ruta para el log: el patrón del controlador ({@code /api/v1/productos/{id}}) si se conoce. Así no se escriben
     * los tokens que algunas rutas públicas llevan en la dirección.
     */
    public static String ruta(HttpServletRequest request) {
        Object patron = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return patron instanceof String s ? s : request.getRequestURI();
    }

    /** Errores que llegan a {@code /error} (fuera de Spring MVC): agregan el {@code idSolicitud}. */
    @Component
    static class AtributosError extends DefaultErrorAttributes {

        @Override
        public Map<String, Object> getErrorAttributes(WebRequest request, ErrorAttributeOptions options) {
            Map<String, Object> atributos = super.getErrorAttributes(request, options);
            FiltroIdSolicitud.actual().ifPresent(id -> atributos.put(ManejadorErrores.ID_SOLICITUD, id));
            return atributos;
        }
    }
}
