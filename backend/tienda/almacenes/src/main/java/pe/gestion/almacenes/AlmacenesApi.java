package pe.gestion.almacenes;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** API pública de almacenes y ubicaciones para otros módulos. */
public interface AlmacenesApi {

    String TIENDA = "TIENDA";

    record AlmacenInfo(UUID id, String codigo, String nombre, String tipo, UUID sedeId, boolean activo) {
        public boolean esTienda() {
            return TIENDA.equals(tipo);
        }
    }

    /** {@code ruta} es la descripción legible (p. ej. "Zona B, Estante 4, Nivel 2"). */
    record UbicacionInfo(UUID id, UUID almacenId, String codigoCompleto, String ruta, boolean activo) {}

    /**
     * Datos espaciales de una ubicación, en metros: posición (x, y, z) desde el origen de su ubicación padre (o desde
     * la esquina del almacén), medidas, y giro en grados sobre el eje vertical (y), antihorario visto desde arriba.
     */
    record Espacio(BigDecimal x, BigDecimal y, BigDecimal z, BigDecimal ancho, BigDecimal alto,
                   BigDecimal profundidad, BigDecimal giro) {}

    /** Medidas de un almacén en metros: ancho (x), alto (y) y profundidad (z). */
    record Medidas(BigDecimal ancho, BigDecimal alto, BigDecimal profundidad) {}

    record Punto(BigDecimal x, BigDecimal y, BigDecimal z) {}

    record NivelInfo(int nivel, String nombre) {}

    /**
     * Ubicación del plano: {@code espacio} es relativo a su padre; {@code posicionAbsoluta} y {@code giroAbsoluto} se
     * miden desde la esquina del almacén y son nulos si ella o un antecesor no tiene posición completa.
     */
    record UbicacionPlano(UUID id, UUID padreId, int nivel, String codigo, String nombre, String codigoCompleto,
                          String ruta, boolean activo, Espacio espacio, Punto posicionAbsoluta,
                          BigDecimal giroAbsoluto) {}

    record PlanoBase(AlmacenInfo almacen, Medidas medidas, List<NivelInfo> niveles, List<UbicacionPlano> ubicaciones) {}

    /**
     * Plano de un almacén con todas sus ubicaciones (activas e inactivas), ordenadas por código completo. Vacío si
     * el almacén no existe o es de una sede a la que el usuario no tiene acceso.
     */
    Optional<PlanoBase> plano(UUID almacenId);

    Optional<AlmacenInfo> almacen(UUID id);

    /** Almacén activo o error de validación sobre {@code campo}. */
    AlmacenInfo activoRequerido(UUID id, String campo);

    /** Valida que la ubicación exista, esté activa y pertenezca al almacén. */
    UbicacionInfo ubicacionRequerida(UUID almacenId, UUID ubicacionId, String campo);

    Optional<AlmacenInfo> tiendaDeSede(UUID sedeId);

    List<AlmacenInfo> tiendas();

    /** Almacenes activos de la sede. */
    List<AlmacenInfo> deSede(UUID sedeId);

    /** Ids de todos los almacenes de la sede, activos e inactivos. */
    List<UUID> todosDeSede(UUID sedeId);

    Map<UUID, AlmacenInfo> almacenes(Collection<UUID> ids);

    Map<UUID, UbicacionInfo> ubicaciones(Collection<UUID> ids);
}
