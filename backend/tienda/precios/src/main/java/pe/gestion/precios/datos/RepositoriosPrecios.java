package pe.gestion.precios.datos;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public final class RepositoriosPrecios {

    private RepositoriosPrecios() {}

    public interface MargenObjetivoRepositorio extends JpaRepository<MargenObjetivo, UUID> {
        Optional<MargenObjetivo> findByCategoriaId(UUID categoriaId);

        Optional<MargenObjetivo> findByProductoId(UUID productoId);
    }

    public interface PrecioLoteRepositorio extends JpaRepository<PrecioLote, UUID> {}

    public interface PrecioProgramadoRepositorio extends JpaRepository<PrecioProgramado, UUID> {
        List<PrecioProgramado> findByProductoIdAndEstadoOrderByDesdeAsc(UUID productoId, String estado);

        boolean existsByProductoIdAndDesdeAndEstado(UUID productoId, LocalDate desde, String estado);

        boolean existsByProductoIdAndDesdeAndEstadoAndSedeIdIsNull(UUID productoId, LocalDate desde, String estado);

        boolean existsByProductoIdAndDesdeAndEstadoAndSedeId(UUID productoId, LocalDate desde, String estado,
                                                             UUID sedeId);

        default boolean pendienteEn(UUID productoId, LocalDate desde, UUID sedeId) {
            return sedeId == null
                    ? existsByProductoIdAndDesdeAndEstadoAndSedeIdIsNull(productoId, desde, PrecioProgramado.PENDIENTE)
                    : existsByProductoIdAndDesdeAndEstadoAndSedeId(productoId, desde, PrecioProgramado.PENDIENTE,
                    sedeId);
        }

        @Query("""
                select p from PrecioProgramado p where p.estado = 'PENDIENTE' and p.desde <= ?1
                order by p.desde asc, p.creadoEn asc""")
        List<PrecioProgramado> vencidos(LocalDate hoy);
    }

    public interface PrecioSedeRepositorio extends JpaRepository<PrecioSede, PrecioSede.Clave> {
        List<PrecioSede> findByProductoId(UUID productoId);

        List<PrecioSede> findBySedeIdAndProductoIdIn(UUID sedeId, Collection<UUID> productoIds);

        Optional<PrecioSede> findByProductoIdAndSedeId(UUID productoId, UUID sedeId);
    }

    public interface PromocionRepositorio extends JpaRepository<Promocion, UUID> {
        @Query("select p from Promocion p where p.estado = 'ACTIVA' and p.desde <= ?1 and p.hasta >= ?1")
        List<Promocion> vigentesEn(LocalDate fecha);

        List<Promocion> findAllByOrderByDesdeDescNombreAsc();

        List<Promocion> findByCampanaIdOrderByNombreAsc(UUID campanaId);

        List<Promocion> findByCampanaIdIn(Collection<UUID> campanaIds);
    }

    public interface CampanaRepositorio extends JpaRepository<Campana, UUID> {
        boolean existsByCodigoNormalizado(String codigoNormalizado);

        Optional<Campana> findByCodigoNormalizado(String codigoNormalizado);

        List<Campana> findAllByOrderByDesdeDescCodigoAsc();

        @Query("select c from Campana c where c.desde <= ?2 and c.hasta >= ?1")
        List<Campana> queSeCruzanCon(LocalDate desde, LocalDate hasta);
    }

    public interface FechaEspecialRepositorio extends JpaRepository<FechaEspecial, UUID> {
        List<FechaEspecial> findAllByOrderByNombreAsc();
    }

    public interface PromocionCupoUsoRepositorio extends JpaRepository<PromocionCupoUso, UUID> {
        List<PromocionCupoUso> findByReferenciaAndLiberadoFalse(String referencia);

        @Query("""
                select u.promocionId, coalesce(sum(u.unidades), 0) from PromocionCupoUso u
                 where u.liberado = false and u.promocionId in ?1 group by u.promocionId""")
        List<Object[]> usadas(Collection<UUID> promocionIds);
    }

    public interface CuponRepositorio extends JpaRepository<Cupon, UUID> {
        List<Cupon> findByCampanaIdOrderByCodigoAsc(UUID campanaId);

        Optional<Cupon> findByCodigoNormalizado(String codigoNormalizado);

        boolean existsByCodigoNormalizado(String codigoNormalizado);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from Cupon c where c.id = ?1")
        Optional<Cupon> bloquear(UUID id);

        List<Cupon> findAllByOrderByCodigoAsc();
    }

    public interface UsoPromocionRepositorio extends JpaRepository<UsoPromocion, UUID> {
        boolean existsByPromocionId(UUID promocionId);

        List<UsoPromocion> findByVentaId(UUID ventaId);

        @Query("""
                select u.promocionId, count(u), coalesce(sum(u.unidades), 0), coalesce(sum(u.descuento), 0)
                  from UsoPromocion u
                 where u.anulado = false and u.ventaId is not null and u.fecha between ?1 and ?2
                   and (?3 = true or u.sedeId in ?4)
                 group by u.promocionId""")
        List<Object[]> resumen(LocalDate desde, LocalDate hasta, boolean todas, Collection<UUID> sedes);
    }

    public interface UsoCuponRepositorio extends JpaRepository<UsoCupon, UUID> {
        boolean existsByCuponId(UUID cuponId);

        long countByCuponIdAndAnuladoFalse(UUID cuponId);

        Optional<UsoCupon> findByVentaId(UUID ventaId);

        Optional<UsoCupon> findFirstByPedidoRefAndAnuladoFalse(String pedidoRef);

        @Query("""
                select u.cuponId, count(u), coalesce(sum(u.descuento), 0) from UsoCupon u
                 where u.anulado = false and u.ventaId is not null and u.fecha between ?1 and ?2
                   and (?3 = true or u.sedeId in ?4)
                 group by u.cuponId""")
        List<Object[]> resumen(LocalDate desde, LocalDate hasta, boolean todas, Collection<UUID> sedes);

        @Query("select u.cuponId, count(u) from UsoCupon u where u.anulado = false and u.cuponId in ?1 group by u.cuponId")
        List<Object[]> usosVigentes(Collection<UUID> cuponIds);
    }
}
