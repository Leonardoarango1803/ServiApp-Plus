package pe.gestion.compartido.error;

import java.net.URI;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.fasterxml.jackson.databind.JsonMappingException;

import pe.gestion.compartido.numeros.NumeroFueraDeLimite;
import pe.gestion.compartido.persistencia.NumeroNoCabeEnColumna;
import pe.gestion.compartido.red.FiltroIdSolicitud;

/** Traduce errores a respuestas RFC 7807 (application/problem+json). */
@RestControllerAdvice
@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
public class ManejadorErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    /** Texto fijo de una solicitud mal formada; nunca lleva el mensaje del intérprete. */
    public static final String SOLICITUD_INVALIDA = "La solicitud no se pudo interpretar";
    /** Campo de los errores con el identificador de la solicitud. */
    public static final String ID_SOLICITUD = "idSolicitud";

    /** Error con su código y, dentro de una solicitud, el {@code idSolicitud} de la cabecera {@code X-Id-Solicitud}. */
    public static ProblemDetail problema(HttpStatus estado, String codigo, String detalle) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(estado, detalle);
        p.setType(URI.create("urn:gestion:error:" + codigo.toLowerCase()));
        p.setProperty("codigo", codigo);
        FiltroIdSolicitud.actual().ifPresent(id -> p.setProperty(ID_SOLICITUD, id));
        return p;
    }

    @ExceptionHandler(ErrorNegocio.class)
    public ResponseEntity<ProblemDetail> negocio(ErrorNegocio e) {
        ProblemDetail p = problema(e.estado(), e.codigo(), e.getMessage());
        e.propiedades().forEach(p::setProperty);
        ResponseEntity.BodyBuilder r = ResponseEntity.status(e.estado());
        if (e.propiedades().get(ErrorNegocio.REINTENTAR_EN) instanceof Number segundos) {
            r.header("Retry-After", String.valueOf(Math.max(1, segundos.longValue())));
        }
        return r.body(p);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> validacion(MethodArgumentNotValidException e) {
        ProblemDetail p = problema(HttpStatus.BAD_REQUEST, "VALIDACION", "La solicitud tiene datos inválidos");
        List<Map<String, String>> errores = e.getBindingResult().getFieldErrors().stream()
                .map(f -> Map.of("campo", f.getField(), "mensaje", String.valueOf(f.getDefaultMessage())))
                .toList();
        p.setProperty("errores", errores);
        return ResponseEntity.badRequest().body(p);
    }

    /** Validación de parámetros cuando el controlador también lleva validación a nivel de método. */
    @ExceptionHandler(org.springframework.web.method.annotation.HandlerMethodValidationException.class)
    public ResponseEntity<ProblemDetail> validacionMetodo(
            org.springframework.web.method.annotation.HandlerMethodValidationException e) {
        ProblemDetail p = problema(HttpStatus.BAD_REQUEST, "VALIDACION", "La solicitud tiene datos inválidos");
        List<Map<String, String>> errores = new java.util.ArrayList<>();
        e.getBeanResults().forEach(b -> b.getFieldErrors().forEach(f ->
                errores.add(Map.of("campo", f.getField(), "mensaje", String.valueOf(f.getDefaultMessage())))));
        e.getValueResults().forEach(v -> v.getResolvableErrors().forEach(r ->
                errores.add(Map.of("campo", String.valueOf(v.getMethodParameter().getParameterName()),
                        "mensaje", String.valueOf(r.getDefaultMessage())))));
        p.setProperty("errores", errores);
        return ResponseEntity.badRequest().body(p);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, MissingRequestHeaderException.class,
            MissingServletRequestPartException.class})
    public ResponseEntity<ProblemDetail> malformado(Exception e) {
        // El mensaje del intérprete trae clases, paquetes y posiciones: solo va al log, nunca a la respuesta.
        log.debug("Solicitud mal formada: {}", e.getMessage());
        String campo = campo(e);
        if (fueraDeLimite(e)) {
            // El JSON o el parámetro se entienden, pero el número no cabe en el límite común: es una validación.
            ProblemDetail p = problema(HttpStatus.BAD_REQUEST, "VALIDACION", "La solicitud tiene datos inválidos");
            p.setProperty("errores", List.of(Map.of("campo", campo != null ? campo : "cuerpo",
                    "mensaje", NumeroFueraDeLimite.MENSAJE)));
            return ResponseEntity.badRequest().body(p);
        }
        ProblemDetail p = problema(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", SOLICITUD_INVALIDA);
        if (campo != null) {
            p.setProperty("campo", campo);
        }
        return ResponseEntity.badRequest().body(p);
    }

    /** Si la causa es un número fuera del límite común ({@link NumeroFueraDeLimite}). */
    static boolean fueraDeLimite(Exception e) {
        for (Throwable c = e; c != null; c = c.getCause() == c ? null : c.getCause()) {
            if (c instanceof NumeroFueraDeLimite) {
                return true;
            }
        }
        return false;
    }

    /** Campo o parámetro afectado por una solicitud mal formada, o nulo si no se conoce. */
    static String campo(Exception e) {
        if (e instanceof MethodArgumentTypeMismatchException t) {
            return t.getName();
        }
        if (e instanceof MissingServletRequestParameterException parametro) {
            return parametro.getParameterName();
        }
        if (e instanceof MissingRequestHeaderException h) {
            return h.getHeaderName();
        }
        if (e instanceof MissingServletRequestPartException parte) {
            return parte.getRequestPartName();
        }
        for (Throwable c = e.getCause(); c != null && c != c.getCause(); c = c.getCause()) {
            if (c instanceof JsonMappingException j) {
                return ruta(j.getPath());
            }
        }
        return null;
    }

    /** Ruta de un campo JSON, como {@code items[0].cantidad}; nula si está vacía. */
    private static String ruta(List<JsonMappingException.Reference> referencias) {
        StringBuilder ruta = new StringBuilder();
        for (JsonMappingException.Reference r : referencias) {
            if (r.getFieldName() != null) {
                if (!ruta.isEmpty()) {
                    ruta.append('.');
                }
                ruta.append(r.getFieldName());
            } else if (r.getIndex() >= 0) {
                ruta.append('[').append(r.getIndex()).append(']');
            }
        }
        return ruta.isEmpty() ? null : ruta.toString();
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> denegado(AccessDeniedException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(problema(HttpStatus.FORBIDDEN, "PERMISO_DENEGADO", "No tiene permiso para esta operación"));
    }

    /** Un número que la base rechazó porque no cabe en su columna: 400 sin campo, porque la base no lo dice. */
    @ExceptionHandler(NumeroNoCabeEnColumna.class)
    public ResponseEntity<ProblemDetail> numeroNoCabe(NumeroNoCabeEnColumna e) {
        log.debug("Número que no cabe en su columna", e);
        return ResponseEntity.badRequest().body(problema(HttpStatus.BAD_REQUEST, "VALIDACION",
                "Un número no cabe en el valor máximo permitido"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> integridad(DataIntegrityViolationException e) {
        log.debug("Violación de integridad", e);
        if (NumeroNoCabeEnColumna.esDesborde(e)) {
            return numeroNoCabe(new NumeroNoCabeEnColumna(e));
        }
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(problema(HttpStatus.CONFLICT, "CONFLICTO", "El registro entra en conflicto con datos existentes"));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ProblemDetail> sinRecurso(NoResourceFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(problema(HttpStatus.NOT_FOUND, "NO_ENCONTRADO", "Recurso no encontrado"));
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ProblemDetail> archivoGrande(Exception e) {
        ProblemDetail p = problema(HttpStatus.BAD_REQUEST, "VALIDACION", "El archivo supera el tamaño permitido");
        p.setProperty("errores", List.of(Map.of("campo", "archivo",
                "mensaje", "El archivo supera el tamaño permitido")));
        return ResponseEntity.badRequest().body(p);
    }
}
