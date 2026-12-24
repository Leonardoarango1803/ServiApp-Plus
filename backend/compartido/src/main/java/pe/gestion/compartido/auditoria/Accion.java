package pe.gestion.compartido.auditoria;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Acción sensible para la auditoría de la empresa: su código ({@code MODULO.VERBO_PARTICIPIO}, como
 * {@code PRECIOS.PRECIO_CAMBIADO}), el recurso afectado, la sede si aplica, los campos que cambiaron y datos extra.
 * Los datos extra nunca deben llevar secretos ni el cuerpo de la solicitud.
 */
public record Accion(String modulo, String codigo, String recursoTipo, String recursoId, UUID sedeId,
                     List<Cambio> cambios, Map<String, Object> detalle) {

    public Accion {
        cambios = cambios == null ? List.of() : List.copyOf(cambios);
        detalle = detalle == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(detalle));
    }

    public static Accion de(String modulo, String codigo, String recursoTipo, Object recursoId) {
        return new Accion(modulo, codigo, recursoTipo, recursoId == null ? null : String.valueOf(recursoId), null,
                List.of(), Map.of());
    }

    public Accion sede(UUID sede) {
        return new Accion(modulo, codigo, recursoTipo, recursoId, sede, cambios, detalle);
    }

    public Accion cambios(Cambios c) {
        return new Accion(modulo, codigo, recursoTipo, recursoId, sedeId, c.lista(), detalle);
    }

    public Accion detalle(String clave, Object valor) {
        Map<String, Object> d = new LinkedHashMap<>(detalle);
        if (valor != null) {
            d.put(clave, valor);
        }
        return new Accion(modulo, codigo, recursoTipo, recursoId, sedeId, cambios, d);
    }
}
