package pe.gestion.personal.datos;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public final class RepositoriosPersonal {

    private RepositoriosPersonal() {}

    public interface PuestoRepositorio extends JpaRepository<Puesto, UUID> {
        boolean existsByNombreIgnoreCase(String nombre);
    }

    public interface RemuneracionRepositorio extends JpaRepository<Puesto.Remuneracion, UUID> {
        List<Puesto.Remuneracion> findByPuestoIdOrderByVigenteDesdeAscRegistradoEnAsc(UUID puestoId);
    }

    public interface CargoRepositorio extends JpaRepository<Cargo, UUID> {
        List<Cargo> findByEmpleadoIdOrderByFechaAscCreadoEnAsc(UUID empleadoId);

        List<Cargo> findByEmpleadoIdInAndFechaBetween(Collection<UUID> empleados, LocalDate desde, LocalDate hasta);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from Cargo c where c.id = ?1")
        Optional<Cargo> bloquear(UUID id);

        /** Todos los cargos del empleado, bloqueados en el mismo orden que {@link #pendientesBloqueados}. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from Cargo c where c.empleadoId = ?1 order by c.fecha, c.creadoEn")
        List<Cargo> bloquearDeEmpleado(UUID empleadoId);

        /** Cargos pendientes del empleado en orden FIFO, bloqueados para descontarlos. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from Cargo c where c.empleadoId = ?1 and c.estado = 'PENDIENTE' order by c.fecha, c.creadoEn")
        List<Cargo> pendientesBloqueados(UUID empleadoId);

        @Query("select c from Cargo c where c.empleadoId = ?1 and c.estado = 'PENDIENTE' order by c.fecha, c.creadoEn")
        List<Cargo> pendientes(UUID empleadoId);
    }

    public interface CondicionPagoRepositorio extends JpaRepository<CondicionPago, UUID> {
        List<CondicionPago> findByEmpleadoIdOrderByVigenteDesdeAsc(UUID empleadoId);

        Optional<CondicionPago> findByEmpleadoIdAndVigenteDesde(UUID empleadoId, LocalDate vigenteDesde);
    }

    public interface AsistenciaRepositorio extends JpaRepository<Asistencia, UUID> {
        Optional<Asistencia> findByEmpleadoIdAndFecha(UUID empleadoId, LocalDate fecha);

        List<Asistencia> findByEmpleadoIdAndFechaBetweenOrderByFechaAsc(UUID empleadoId, LocalDate desde, LocalDate hasta);

        List<Asistencia> findByEmpleadoIdInAndFechaBetween(Collection<UUID> empleados, LocalDate desde, LocalDate hasta);

        @Modifying
        @Query("update Asistencia a set a.periodoId = ?2 where a.empleadoId = ?1 and a.fecha between ?3 and ?4")
        int cerrar(UUID empleadoId, UUID periodoId, LocalDate desde, LocalDate hasta);

        @Modifying
        @Query("update Asistencia a set a.periodoId = null where a.periodoId = ?1")
        int reabrir(UUID periodoId);
    }

    public interface AlertaAtendidaRepositorio extends JpaRepository<AlertaAtendida, UUID> {
        Optional<AlertaAtendida> findByEmpleadoIdAndDesde(UUID empleadoId, LocalDate desde);

        List<AlertaAtendida> findByEmpleadoIdIn(Collection<UUID> empleados);
    }

    public interface PeriodoRepositorio extends JpaRepository<PeriodoPago, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select p from PeriodoPago p where p.id = ?1")
        Optional<PeriodoPago> bloquear(UUID id);

        @Query("select p from PeriodoPago p where p.empleadoId = ?1 and p.estado <> 'ANULADO' order by p.hasta desc")
        List<PeriodoPago> vigentesDe(UUID empleadoId);

        List<PeriodoPago> findByEmpleadoIdOrderByDesdeDesc(UUID empleadoId);

        List<PeriodoPago> findBySedeIdOrderByHastaDescDesdeDesc(UUID sedeId);

        @Query("select p from PeriodoPago p where p.empleadoId in ?1 and p.estado in ('CONFIRMADO', 'PAGADO') "
                + "and p.hasta >= ?2 and p.desde <= ?3")
        List<PeriodoPago> cerradosEntre(Collection<UUID> empleados, LocalDate desde, LocalDate hasta);

        @Query("select p from PeriodoPago p where p.sedeId = ?1 and p.estado in ('BORRADOR', 'CONFIRMADO') order by p.hasta")
        List<PeriodoPago> pendientesDeSede(UUID sedeId);

        @Query("select p from PeriodoPago p where p.sedeId = ?1 and p.hasta = ?2 and p.estado <> 'ANULADO'")
        List<PeriodoPago> deSedeYFecha(UUID sedeId, LocalDate fecha);
    }

    public interface DiaPeriodoRepositorio extends JpaRepository<DetallePeriodo.Dia, UUID> {
        List<DetallePeriodo.Dia> findByPeriodoIdOrderByFechaAsc(UUID periodoId);

        @Modifying
        @Query("delete from PeriodoDia d where d.periodoId = ?1")
        void eliminarDe(UUID periodoId);
    }

    public interface ConceptoRepositorio extends JpaRepository<DetallePeriodo.Concepto, UUID> {
        List<DetallePeriodo.Concepto> findByPeriodoId(UUID periodoId);

        @Modifying
        @Query("delete from PeriodoConcepto c where c.periodoId = ?1")
        void eliminarDe(UUID periodoId);
    }

    public interface PagoCuentaRepositorio extends JpaRepository<DetallePeriodo.PagoCuenta, UUID> {
        List<DetallePeriodo.PagoCuenta> findByPeriodoIdAndVigenteTrue(UUID periodoId);

        @Modifying
        @Query("delete from PeriodoPagoCuenta c where c.periodoId = ?1")
        void eliminarDe(UUID periodoId);

        @Query("select c.movimientoCajaId from PeriodoPagoCuenta c, PeriodoPago p "
                + "where c.periodoId = p.id and c.vigente = true and c.excluido = false and p.estado <> 'ANULADO' "
                + "and p.id <> ?1")
        List<UUID> usadosPorOtros(UUID periodoId);
    }

    public interface DescuentoCargoRepositorio extends JpaRepository<DetallePeriodo.DescuentoCargo, UUID> {
        List<DetallePeriodo.DescuentoCargo> findByPeriodoIdAndVigenteTrue(UUID periodoId);

        List<DetallePeriodo.DescuentoCargo> findByCargoIdInAndVigenteTrue(Collection<UUID> cargos);

        boolean existsByCargoIdAndVigenteTrue(UUID cargoId);
    }

    public interface PagoPlanillaRepositorio extends JpaRepository<PagoPlanilla, UUID> {
        /** El periodo del pago, sin cargar el pago: se lee después de bloquear el periodo. */
        @Query("select g.periodoId from PagoPlanilla g where g.id = ?1")
        Optional<UUID> periodoDe(UUID pagoId);

        List<PagoPlanilla> findByIdempotenciaStartingWith(String prefijo);

        Optional<PagoPlanilla> findByIdempotencia(String idempotencia);

        List<PagoPlanilla> findByPeriodoIdOrderByCreadoEnAsc(UUID periodoId);

        List<PagoPlanilla> findByPeriodoIdIn(Collection<UUID> periodos);

        /** Pagos vigentes de los empleados en el rango: [empleadoId, fecha]. */
        @Query("select p.empleadoId, g.fecha from PagoPlanilla g, PeriodoPago p where g.periodoId = p.id "
                + "and g.estado = 'VIGENTE' and p.empleadoId in ?1 and g.fecha between ?2 and ?3")
        List<Object[]> pagosEntre(Collection<UUID> empleados, LocalDate desde, LocalDate hasta);
    }

    public interface EmpleadoRepositorio extends JpaRepository<Empleado, UUID> {
        Optional<Empleado> findByTipoDocumentoAndNumeroDocumento(String tipoDocumento, String numeroDocumento);

        boolean existsByTipoDocumento(String tipoDocumento);

        List<Empleado> findBySedeIdOrderByApellidosAscNombresAsc(UUID sedeId);

        List<Empleado> findAllByOrderByApellidosAscNombresAsc();

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select e from Empleado e where e.id = ?1")
        Optional<Empleado> bloquear(UUID id);
    }

    public interface TurnoRepositorio extends JpaRepository<Turno, UUID> {
        boolean existsByNombreIgnoreCase(String nombre);
    }

    public interface HorarioRepositorio extends JpaRepository<Horario, UUID> {
        @Query("select h from Horario h where h.empleadoId = ?1 and h.inicio < ?3 and h.fin > ?2")
        List<Horario> superpuestos(UUID empleadoId, LocalDateTime inicio, LocalDateTime fin);

        @Query("select h from Horario h where h.empleadoId in ?1 and h.fecha between ?2 and ?3 order by h.fecha, h.inicio")
        List<Horario> deEmpleados(Collection<UUID> empleados, LocalDate desde, LocalDate hasta);

        @Modifying
        @Query("delete from Horario h where h.empleadoId = ?1 and h.fecha > ?2")
        int eliminarPosteriores(UUID empleadoId, LocalDate fecha);
    }
}
