package pe.gestion.ventas.datos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public final class RepositoriosVentas {

    private RepositoriosVentas() {}

    public interface ClienteRepositorio extends JpaRepository<Cliente, UUID> {
        Optional<Cliente> findByTipoDocumentoAndNumeroDocumento(String tipoDocumento, String numeroDocumento);

        boolean existsByTipoDocumento(String tipoDocumento);

        @Query("""
                select c from Cliente c where lower(c.nombre) like ?1 or c.numeroDocumento like ?1
                order by c.nombre""")
        List<Cliente> buscar(String patron);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from Cliente c where c.id = ?1")
        Optional<Cliente> bloquear(UUID id);
    }

    public interface CuentaCobrarRepositorio extends JpaRepository<CuentaCobrar, UUID> {
        Optional<CuentaCobrar> findByVentaId(UUID ventaId);

        List<CuentaCobrar> findByClienteIdOrderByEmisionAscCreadoEnAsc(UUID clienteId);

        List<CuentaCobrar> findByEstadoAndEmisionLessThanEqual(String estado, LocalDate corte);

        List<CuentaCobrar> findByEstadoAndVencimientoLessThanEqualOrderByVencimientoAsc(String estado, LocalDate hasta);

        List<CuentaCobrar> findByClienteIdAndEstadoOrderByEmisionAscCreadoEnAsc(UUID clienteId, String estado);

        /** Deuda de cada cliente en las sedes indicadas: {@code [clienteId, saldo]}. */
        @Query("select c.clienteId, sum(c.saldo) from CuentaCobrar c where c.estado <> 'ANULADA' "
                + "and c.clienteId in ?1 and c.sedeId in ?2 group by c.clienteId")
        List<Object[]> saldos(Collection<UUID> clientes, Collection<UUID> sedes);
    }

    public interface CobroRepositorio extends JpaRepository<Cobro, UUID> {
        Optional<Cobro> findByIdempotencia(String idempotencia);

        List<Cobro> findByClienteIdOrderByFechaAscCreadoEnAsc(UUID clienteId);
    }

    public interface CobroAplicacionRepositorio extends JpaRepository<CobroAplicacion, UUID> {
        List<CobroAplicacion> findByCobroId(UUID cobroId);

        List<CobroAplicacion> findByCuentaId(UUID cuentaId);

        List<CobroAplicacion> findByCuentaIdIn(Collection<UUID> cuentas);
    }

    public record DiaReporte(UUID sedeId, LocalDate fecha) {}

    public interface ReporteDiarioRepositorio extends JpaRepository<ReporteDiario, UUID> {
        Optional<ReporteDiario> findBySedeIdAndFecha(UUID sedeId, LocalDate fecha);

        List<ReporteDiario> findByFechaBetweenOrderByFechaAsc(LocalDate desde, LocalDate hasta);

        /** Sede y fecha del reporte sin cargarlo, para bloquear el día antes de leerlo. */
        @Query("select new pe.gestion.ventas.datos.RepositoriosVentas$DiaReporte(r.sedeId, r.fecha) "
                + "from ReporteDiario r where r.id = ?1")
        Optional<DiaReporte> diaDe(UUID id);

        @Query("select count(r) > 0 from ReporteDiario r join r.pagos p where key(p) = ?1")
        boolean usaMedio(String medio);
    }

    public interface VentaSinRegistroRepositorio extends JpaRepository<VentaSinRegistro, UUID> {
        List<VentaSinRegistro> findByFechaBetween(LocalDate desde, LocalDate hasta);
    }

    public interface HistorialReporteRepositorio extends JpaRepository<ReporteDiarioHistorial, UUID> {
        List<ReporteDiarioHistorial> findByReporteIdOrderByFechaAsc(UUID reporteId);
    }

    public interface ConsumoPersonalRepositorio extends JpaRepository<ConsumoPersonal, UUID> {
        List<ConsumoPersonal> findBySedeIdAndFechaBetweenOrderByFechaAsc(UUID sedeId, LocalDate desde, LocalDate hasta);

        List<ConsumoPersonal> findByFechaBetweenOrderByFechaAsc(LocalDate desde, LocalDate hasta);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from ConsumoPersonal c where c.id = ?1")
        Optional<ConsumoPersonal> bloquear(UUID id);
    }

    public interface VentaRepositorio extends JpaRepository<Venta, UUID> {
        Optional<Venta> findByIdempotencia(String idempotencia);

        @Query("select v from Venta v where v.fechaHora >= ?1 and v.fechaHora < ?2 order by v.fechaHora")
        List<Venta> entre(OffsetDateTime desde, OffsetDateTime hasta);

        /** Ids de las ventas entre dos momentos que no están confirmadas (devueltas o anuladas). */
        @Query("select v.id from Venta v where v.fechaHora >= ?1 and v.fechaHora < ?2 and v.estado <> 'CONFIRMADA'")
        List<UUID> noConfirmadasEntre(OffsetDateTime desde, OffsetDateTime hasta);

        Optional<Venta> findBySedeIdAndNumero(UUID sedeId, long numero);

        /**
         * Ventas de una sede entre dos momentos, de la más reciente a la más antigua. {@code medio} y {@code estado}
         * vacíos no filtran; con {@code corregidas}, solo las anuladas, las devueltas y las que tienen una devolución.
         */
        @Query("""
                select v from Venta v
                 where v.sedeId = :sede and v.fechaHora >= :desde and v.fechaHora < :hasta
                   and (:estado = '' or v.estado = :estado)
                   and (:medio = '' or exists (select 1 from VentaPago p where p.ventaId = v.id and p.medioPago = :medio))
                   and (:corregidas = false or v.estado <> 'CONFIRMADA'
                        or exists (select 1 from VentaDevolucion d where d.ventaId = v.id))
                 order by v.fechaHora desc, v.numero desc""")
        Page<Venta> listar(UUID sede, OffsetDateTime desde, OffsetDateTime hasta, String estado, String medio,
                           boolean corregidas, Pageable pagina);

        /** Lee la venta bloqueando su fila hasta el fin de la transacción (devoluciones y anulación). */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select v from Venta v where v.id = ?1")
        Optional<Venta> bloquear(UUID id);
    }

    public interface LineaVentaRepositorio extends JpaRepository<VentaDetalle.Linea, UUID> {
        List<VentaDetalle.Linea> findByVentaId(UUID ventaId);

        /** Cuántos productos distintos lleva cada venta: (ventaId, productos). */
        @Query("select l.ventaId, count(distinct l.productoId) from VentaLinea l where l.ventaId in ?1 group by l.ventaId")
        List<Object[]> productosPorVenta(Collection<UUID> ventas);

        /** Líneas en el orden de su id en la base, el mismo que usan las vistas de reportes para el prorrateo. */
        List<VentaDetalle.Linea> findByVentaIdOrderByIdAsc(UUID ventaId);
    }

    public interface DevolucionRepositorio extends JpaRepository<VentaDevolucion, UUID> {
        List<VentaDevolucion> findByVentaIdOrderByFechaHoraAsc(UUID ventaId);

        @Query("select distinct d.ventaId from VentaDevolucion d where d.ventaId in ?1")
        java.util.Set<UUID> conDevolucion(Collection<UUID> ventas);

        @Query("select d from VentaDevolucion d where d.fechaHora >= ?1 and d.fechaHora < ?2 order by d.fechaHora")
        List<VentaDevolucion> entre(OffsetDateTime desde, OffsetDateTime hasta);
    }

    public interface DevolucionLineaRepositorio extends JpaRepository<VentaDevolucion.Linea, UUID> {
        List<VentaDevolucion.Linea> findByDevolucionId(UUID devolucionId);

        List<VentaDevolucion.Linea> findByVentaLineaIdIn(Collection<UUID> ventaLineaIds);
    }

    public interface PagoVentaRepositorio extends JpaRepository<VentaDetalle.Pago, UUID> {
        List<VentaDetalle.Pago> findByVentaId(UUID ventaId);

        List<VentaDetalle.Pago> findByVentaIdIn(Collection<UUID> ventas);

        boolean existsByMedioPago(String medioPago);
    }
}
