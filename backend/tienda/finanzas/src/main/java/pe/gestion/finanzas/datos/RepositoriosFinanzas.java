package pe.gestion.finanzas.datos;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositorios del módulo de finanzas. */
public final class RepositoriosFinanzas {

    private RepositoriosFinanzas() {}

    public interface CuentaRepositorio extends JpaRepository<CuentaDinero, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from CuentaDinero c where c.id = :id")
        Optional<CuentaDinero> bloquear(@Param("id") UUID id);

        @Query("select count(c) > 0 from CuentaDinero c where c.activo = true and lower(c.nombre) = lower(:nombre) "
                + "and c.id <> :id")
        boolean nombreEnUso(@Param("nombre") String nombre, @Param("id") UUID id);

        List<CuentaDinero> findAllByOrderByNombreAsc();
    }

    public interface MovimientoRepositorio extends JpaRepository<CuentaMovimiento, UUID> {
        @Query("""
                select m from CuentaMovimiento m
                 where m.cuentaId = :cuenta and (cast(:desde as date) is null or m.fecha >= :desde)
                   and (cast(:hasta as date) is null or m.fecha <= :hasta)
                 order by m.fecha, m.registradoEn""")
        List<CuentaMovimiento> deCuenta(@Param("cuenta") UUID cuenta, @Param("desde") LocalDate desde,
                                        @Param("hasta") LocalDate hasta);

        @Query("""
                select m from CuentaMovimiento m
                 where m.origen = :origen and m.referenciaId = :referencia and m.revierteId is null
                   and m.revertido = false
                 order by m.registradoEn""")
        List<CuentaMovimiento> vigentes(@Param("origen") String origen, @Param("referencia") UUID referencia);

        List<CuentaMovimiento> findByLiquidacionIdOrderByRegistradoEnAsc(UUID liquidacionId);
    }

    public interface MedioCuentaRepositorio extends JpaRepository<MedioCuenta, UUID> {
        List<MedioCuenta> findByMedioPago(String medioPago);

        List<MedioCuenta> findByCuentaId(UUID cuentaId);
    }

    public interface LiquidacionRepositorio extends JpaRepository<LiquidacionTarjeta, UUID> {
        Optional<LiquidacionTarjeta> findByCuentaIdAndFechaVentaAndEstado(UUID cuentaId, LocalDate fechaVenta,
                                                                          String estado);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select l from LiquidacionTarjeta l where l.id = :id")
        Optional<LiquidacionTarjeta> bloquear(@Param("id") UUID id);

        @Query("""
                select l from LiquidacionTarjeta l
                 where (:estado is null or l.estado = :estado) and (:cuenta is null or l.cuentaId = :cuenta)
                 order by l.fechaVenta, l.cuentaId""")
        List<LiquidacionTarjeta> buscar(@Param("estado") String estado, @Param("cuenta") UUID cuenta);
    }

    public interface AporteRepositorio extends JpaRepository<PrestamoDetalle.Aporte, PrestamoDetalle.AporteClave> {
        List<PrestamoDetalle.Aporte> findByReporteId(UUID reporteId);
    }

    public interface PrestamoRepositorio extends JpaRepository<Prestamo, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select p from Prestamo p where p.id = :id")
        Optional<Prestamo> bloquear(@Param("id") UUID id);

        Optional<Prestamo> findByIdempotencia(String idempotencia);

        @Query("""
                select p from Prestamo p
                 where (:direccion is null or p.direccion = :direccion) and (:estado is null or p.estado = :estado)
                   and (:texto is null or lower(p.contraparte) like :texto)
                 order by p.fechaDesembolso desc, p.numero desc""")
        List<Prestamo> buscar(@Param("direccion") String direccion, @Param("estado") String estado,
                              @Param("texto") String texto);

        List<Prestamo> findByEstado(String estado);
    }

    public interface CuotaRepositorio extends JpaRepository<PrestamoCuota, UUID> {
        List<PrestamoCuota> findByPrestamoIdAndReemplazadaFalseOrderByNumeroAsc(UUID prestamoId);

        List<PrestamoCuota> findByPrestamoIdOrderByNumeroAsc(UUID prestamoId);
    }

    public interface PagoRepositorio extends JpaRepository<PrestamoPago, UUID> {
        Optional<PrestamoPago> findByIdempotencia(String idempotencia);

        List<PrestamoPago> findByPrestamoIdOrderByFechaAscCreadoEnAsc(UUID prestamoId);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select p from PrestamoPago p where p.id = :id")
        Optional<PrestamoPago> bloquear(@Param("id") UUID id);

        @Query("""
                select p from PrestamoPago p
                 where p.estado = 'VIGENTE' and p.fecha between :desde and :hasta
                 order by p.fecha""")
        List<PrestamoPago> vigentesEntre(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);
    }

    public interface AplicacionRepositorio extends JpaRepository<PrestamoDetalle.Aplicacion, UUID> {
        List<PrestamoDetalle.Aplicacion> findByPagoId(UUID pagoId);

        boolean existsByCuotaId(UUID cuotaId);
    }

    public interface InteresRepositorio extends JpaRepository<PrestamoDetalle.Interes, UUID> {
        List<PrestamoDetalle.Interes> findByPrestamoIdOrderByDesdeAscRegistradoEnAsc(UUID prestamoId);
    }

    public interface EventoRepositorio extends JpaRepository<PrestamoDetalle.Evento, UUID> {
        List<PrestamoDetalle.Evento> findByPrestamoIdOrderByRegistradoEnAsc(UUID prestamoId);
    }

    public interface CompraRepositorio extends JpaRepository<PrestamoDetalle.Compra, PrestamoDetalle.CompraClave> {
        List<PrestamoDetalle.Compra> findByPrestamoId(UUID prestamoId);

        List<PrestamoDetalle.Compra> findByCompraId(UUID compraId);
    }
}
