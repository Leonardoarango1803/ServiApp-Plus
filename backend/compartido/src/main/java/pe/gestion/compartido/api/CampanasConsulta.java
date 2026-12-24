package pe.gestion.compartido.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Campañas vigentes para la tienda web. La implementa precios; la consume tiendaweb en la empresa actual para la
 * página pública de una campaña.
 */
public interface CampanasConsulta {

    /** Promoción vigente de la campaña: nombre, tipo y hasta cuándo rige. */
    record PromocionVigente(UUID id, String nombre, String tipo, LocalDate hasta) {}

    /** {@code canales} vacío = todos. Los destacados están en su orden: cada uno es un producto o un modelo. */
    record CampanaVigente(UUID id, String codigo, String nombre, String descripcion, LocalDate desde,
                          LocalDate hasta, List<String> canales, boolean conBanner, List<Destacado> destacados,
                          List<PromocionVigente> promociones) {}

    record Destacado(UUID productoId, UUID modeloId) {}

    record Banner(String tipo, String sha256, byte[] contenido) {}

    /** La campaña del código (sin distinguir mayúsculas), si está ACTIVA en la fecha. */
    Optional<CampanaVigente> activa(String codigo, LocalDate fecha);

    /** El banner de la campaña del código, si está ACTIVA en la fecha y tiene banner. */
    Optional<Banner> banner(String codigo, LocalDate fecha);
}
