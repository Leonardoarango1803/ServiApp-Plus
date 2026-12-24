package pe.gestion.catalogo;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Fotos de productos para otros módulos (la tienda web). */
public interface FotosApi {

    /** Foto de un producto; {@code orden} 1 es la principal. */
    record FotoInfo(UUID id, UUID productoId, int orden, String tipo, String sha256) {}

    /** Foto con su contenido. */
    record FotoArchivo(FotoInfo info, byte[] contenido) {}

    /** Fotos de los productos dados, en orden, agrupadas por producto. */
    Map<UUID, List<FotoInfo>> fotos(Collection<UUID> productoIds);

    /** Foto con su contenido, si existe y su archivo está disponible. */
    Optional<FotoArchivo> archivo(UUID fotoId);
}
