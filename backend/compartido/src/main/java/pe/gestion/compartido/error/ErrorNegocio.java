package pe.gestion.compartido.error;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;

/** Error de negocio que se traduce a una respuesta RFC 7807. */
public class ErrorNegocio extends RuntimeException {

    private final HttpStatus estado;
    private final String codigo;
    private final Map<String, Object> propiedades = new LinkedHashMap<>();

    public ErrorNegocio(HttpStatus estado, String codigo, String mensaje) {
        super(mensaje);
        this.estado = estado;
        this.codigo = codigo;
    }

    /** Propiedad con los segundos de espera; el manejador la devuelve también en la cabecera {@code Retry-After}. */
    public static final String REINTENTAR_EN = "reintentarEn";

    public ErrorNegocio con(String clave, Object valor) {
        propiedades.put(clave, valor);
        return this;
    }

    public HttpStatus estado() { return estado; }
    public String codigo() { return codigo; }
    public Map<String, Object> propiedades() { return propiedades; }

    public static ErrorNegocio noEncontrado(String mensaje) {
        return new ErrorNegocio(HttpStatus.NOT_FOUND, "NO_ENCONTRADO", mensaje);
    }

    public static ErrorNegocio conflicto(String mensaje) {
        return new ErrorNegocio(HttpStatus.CONFLICT, "CONFLICTO", mensaje);
    }

    public static ErrorNegocio validacion(String campo, String mensaje) {
        return new ErrorNegocio(HttpStatus.BAD_REQUEST, "VALIDACION", mensaje)
                .con("errores", List.of(Map.of("campo", campo, "mensaje", mensaje)));
    }

    public static ErrorNegocio regla(String codigo, String mensaje) {
        return new ErrorNegocio(HttpStatus.UNPROCESSABLE_ENTITY, codigo, mensaje);
    }

    public static ErrorNegocio accesoDenegado(String codigo, String mensaje) {
        return new ErrorNegocio(HttpStatus.FORBIDDEN, codigo, mensaje);
    }

    public static ErrorNegocio noAutorizado(String mensaje) {
        return new ErrorNegocio(HttpStatus.UNAUTHORIZED, "NO_AUTORIZADO", mensaje);
    }

    public static ErrorNegocio noDisponible(String codigo, String mensaje) {
        return new ErrorNegocio(HttpStatus.SERVICE_UNAVAILABLE, codigo, mensaje);
    }
}
