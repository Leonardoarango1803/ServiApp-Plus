package pe.gestion.finanzas.datos;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** Repositorios de los gastos fijos y los contratos de alquiler. */
public final class RepositoriosGastosAlquileres {

    private RepositoriosGastosAlquileres() {}

    // ---------- Gastos fijos ----------

    public interface GastoRepositorio extends JpaRepository<GastoFijo, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select g from GastoFijo g where g.id = :id")
        Optional<GastoFijo> bloquear(@Param("id") UUID id);

        List<GastoFijo> findAllByOrderByNombreAsc();

        List<GastoFijo> findByActivoTrue();
    }

    public interface ObligacionRepositorio extends JpaRepository<GastoObligacion, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select o from GastoObligacion o where o.id = :id")
        Optional<GastoObligacion> bloquear(@Param("id") UUID id);

        List<GastoObligacion> findByGastoIdOrderByPeriodoInicioAsc(UUID gastoId);

        @Query("""
                select o from GastoObligacion o
                 where o.vencimiento between :desde and :hasta
                 order by o.vencimiento, o.gastoId""")
        List<GastoObligacion> venceEntre(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

        @Query("select o from GastoObligacion o where o.omitida = false and o.vencimiento <= :hasta order by o.vencimiento")
        List<GastoObligacion> noOmitidasHasta(@Param("hasta") LocalDate hasta);
    }

    public interface GastoPagoRepositorio extends JpaRepository<GastoPago, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select p from GastoPago p where p.id = :id")
        Optional<GastoPago> bloquear(@Param("id") UUID id);

        Optional<GastoPago> findByIdempotencia(String idempotencia);

        List<GastoPago> findByObligacionIdOrderByFechaAscCreadoEnAsc(UUID obligacionId);

        boolean existsByObligacionId(UUID obligacionId);
    }

    // ---------- Alquileres ----------

    public interface ContratoRepositorio extends JpaRepository<AlquilerContrato, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from AlquilerContrato c where c.id = :id")
        Optional<AlquilerContrato> bloquear(@Param("id") UUID id);

        Optional<AlquilerContrato> findByIdempotencia(String idempotencia);

        @Query("""
                select c from AlquilerContrato c
                 where (:direccion is null or c.direccion = :direccion) and (:estado is null or c.estado = :estado)
                   and (:texto is null or lower(c.contraparte) like :texto)
                 order by c.inicio desc, c.numero desc""")
        List<AlquilerContrato> buscar(@Param("direccion") String direccion, @Param("estado") String estado,
                                      @Param("texto") String texto);

        List<AlquilerContrato> findByEstadoIn(List<String> estados);

        List<AlquilerContrato> findByContratoLocalId(UUID contratoLocalId);
    }

    public interface RentaRepositorio extends JpaRepository<AlquilerRenta, UUID> {
        List<AlquilerRenta> findByContratoIdOrderByDesdeAscRegistradoEnAsc(UUID contratoId);
    }

    public interface CuotaAlquilerRepositorio extends JpaRepository<AlquilerCuota, UUID> {
        List<AlquilerCuota> findByContratoIdOrderByMesAsc(UUID contratoId);

        Optional<AlquilerCuota> findByContratoIdAndMes(UUID contratoId, LocalDate mes);

        @Query("select c from AlquilerCuota c where c.contratoId in :contratos and c.mes between :desde and :hasta")
        List<AlquilerCuota> deContratosEntre(@Param("contratos") List<UUID> contratos, @Param("desde") LocalDate desde,
                                             @Param("hasta") LocalDate hasta);
    }

    public interface ServicioRepositorio extends JpaRepository<AlquilerServicio, UUID> {
        List<AlquilerServicio> findByContratoId(UUID contratoId);

        List<AlquilerServicio> findByGastoId(UUID gastoId);
    }

    public interface CargoRepositorio extends JpaRepository<AlquilerCargo, UUID> {
        List<AlquilerCargo> findByCuotaIdOrderByRegistradoEnAsc(UUID cuotaId);

        List<AlquilerCargo> findByContratoIdOrderByRegistradoEnAsc(UUID contratoId);

        List<AlquilerCargo> findByObligacionIdAndServicioId(UUID obligacionId, UUID servicioId);

        List<AlquilerCargo> findByServicioId(UUID servicioId);
    }

    public interface AlquilerPagoRepositorio extends JpaRepository<AlquilerPago, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select p from AlquilerPago p where p.id = :id")
        Optional<AlquilerPago> bloquear(@Param("id") UUID id);

        Optional<AlquilerPago> findByIdempotencia(String idempotencia);

        List<AlquilerPago> findByContratoIdOrderByFechaAscCreadoEnAsc(UUID contratoId);
    }

    public interface AlquilerAplicacionRepositorio extends JpaRepository<AlquilerAplicacion, UUID> {
        List<AlquilerAplicacion> findByPagoId(UUID pagoId);

        List<AlquilerAplicacion> findByCuotaId(UUID cuotaId);

        boolean existsByCuotaId(UUID cuotaId);
    }

    public interface PagoMovimientoRepositorio extends JpaRepository<AlquilerPagoMovimiento, UUID> {
        List<AlquilerPagoMovimiento> findByPagoId(UUID pagoId);
    }

    public interface GarantiaRepositorio extends JpaRepository<AlquilerGarantia, UUID> {
        List<AlquilerGarantia> findByContratoIdOrderByRegistradoEnAsc(UUID contratoId);
    }

    public interface AlquilerEventoRepositorio extends JpaRepository<AlquilerEvento, UUID> {
        List<AlquilerEvento> findByContratoIdOrderByRegistradoEnAsc(UUID contratoId);
    }
}
