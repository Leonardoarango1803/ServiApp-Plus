package pe.gestion.compartido.error;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletResponse;

/** Escribe un ProblemDetail directamente en la respuesta (para filtros, fuera de Spring MVC). */
public final class RespuestaProblema {

    private RespuestaProblema() {}

    public static void escribir(HttpServletResponse respuesta, ObjectMapper mapper, HttpStatus estado,
                                String codigo, String detalle) throws IOException {
        ProblemDetail p = ManejadorErrores.problema(estado, codigo, detalle);
        respuesta.setStatus(estado.value());
        respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        respuesta.setCharacterEncoding("UTF-8");
        mapper.writeValue(respuesta.getOutputStream(), p);
    }

    public static void escribir(HttpServletResponse respuesta, ObjectMapper mapper, ErrorNegocio e) throws IOException {
        ProblemDetail p = ManejadorErrores.problema(e.estado(), e.codigo(), e.getMessage());
        e.propiedades().forEach(p::setProperty);
        respuesta.setStatus(e.estado().value());
        respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        respuesta.setCharacterEncoding("UTF-8");
        mapper.writeValue(respuesta.getOutputStream(), p);
    }
}
