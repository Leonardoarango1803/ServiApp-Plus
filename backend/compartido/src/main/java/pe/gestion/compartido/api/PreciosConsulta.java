package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Precio vigente de un producto en una sede: el precio propio de la sede si existe y, si no, el precio base. Lo
 * implementa el módulo de precios; sin el módulo PRECIOS activo no hay precios de sede.
 */
public interface PreciosConsulta {

    /** Precios de sede de los productos que lo tienen en esa sede; los demás usan su precio base. */
    Map<UUID, BigDecimal> preciosDeSede(UUID sedeId, Collection<UUID> productoIds);

    /** Precio vigente en la sede, partiendo del precio base que conoce quien pregunta. */
    default BigDecimal precioEn(UUID productoId, UUID sedeId, BigDecimal precioBase) {
        if (sedeId == null || productoId == null) {
            return precioBase;
        }
        BigDecimal propio = preciosDeSede(sedeId, java.util.List.of(productoId)).get(productoId);
        return propio == null ? precioBase : propio;
    }
}
