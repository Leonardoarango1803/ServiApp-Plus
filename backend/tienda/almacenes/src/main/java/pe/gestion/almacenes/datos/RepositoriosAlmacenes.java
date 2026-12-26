package pe.gestion.almacenes.datos;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public final class RepositoriosAlmacenes {

    private RepositoriosAlmacenes() {}

    public interface AlmacenRepositorio extends JpaRepository<Almacen, UUID> {
        boolean existsByCodigo(String codigo);

        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("select a from Almacen a where a.id = ?1")
        Optional<Almacen> bloquear(UUID id);

        /** Sede del almacén sin cargar la entidad, para revisar el acceso antes de bloquear nada. */
        @Query("select a.sedeId from Almacen a where a.id = ?1")
        Optional<UUID> sedeDe(UUID id);

        /** Almacenes de una sede, bloqueados en orden de identificador (cierre de la sede). */
        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("select a from Almacen a where a.sedeId = ?1 order by a.id")
        List<Almacen> bloquearDeSede(UUID sedeId);

        @Query("select a from Almacen a where a.sedeId = ?1 and a.tipo = 'TIENDA' and a.activo = true")
        Optional<Almacen> tiendaDeSede(UUID sedeId);

        @Query("select a from Almacen a where a.tipo = 'TIENDA' and a.activo = true")
        List<Almacen> tiendas();

        List<Almacen> findAllByOrderByCodigoAsc();

        List<Almacen> findBySedeIdInOrderByCodigoAsc(java.util.Collection<UUID> sedeIds);

        List<Almacen> findBySedeIdAndActivoTrueOrderByCodigoAsc(UUID sedeId);

        List<Almacen> findBySedeId(UUID sedeId);
    }

    public interface NivelUbicacionRepositorio extends JpaRepository<NivelUbicacion, Integer> {
        List<NivelUbicacion> findAllByOrderByNivelAsc();
    }

    public interface UbicacionRepositorio extends JpaRepository<Ubicacion, UUID> {
        boolean existsByAlmacenIdAndCodigoCompleto(UUID almacenId, String codigoCompleto);

        List<Ubicacion> findByAlmacenIdOrderByCodigoCompletoAsc(UUID almacenId);

        @Query("select max(u.nivel) from Ubicacion u")
        Integer nivelMaximoUsado();
    }
}
