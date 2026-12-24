package pe.gestion.facturacion.datos;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

/** Repositorios de la configuración de facturación: cuentas del proveedor, series y códigos de establecimiento. */
public final class RepositoriosConfiguracionFacturacion {

    private RepositoriosConfiguracionFacturacion() {}

    public interface CuentaFacturacionRepositorio extends JpaRepository<CuentaFacturacion, UUID> {
        List<CuentaFacturacion> findByEliminadaFalseOrderByCreadoEnAsc();

        Optional<CuentaFacturacion> findByModoAndActivaTrue(String modo);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from CuentaFacturacion c where c.id = ?1")
        Optional<CuentaFacturacion> paraActualizar(UUID id);

        /** Si alguna cuenta (aun eliminada) del proveedor se verificó con éxito en modo PRUEBA. */
        boolean existsByProveedorAndPruebaVerificadaEnIsNotNull(String proveedor);

        /**
         * Comprobantes, resúmenes diarios y comunicaciones de baja de la cuenta sin estado final (PENDIENTE o
         * ENVIADO).
         */
        @Query(nativeQuery = true, value = "SELECT (SELECT count(*) FROM comprobante WHERE cuenta_id = ?1 "
                + "AND estado IN ('PENDIENTE', 'ENVIADO')) + (SELECT count(*) FROM resumen_diario WHERE cuenta_id = ?1 "
                + "AND estado IN ('PENDIENTE', 'ENVIADO')) + (SELECT count(*) FROM comunicacion_baja "
                + "WHERE cuenta_id = ?1 AND estado IN ('PENDIENTE', 'ENVIADO'))")
        long enCurso(UUID cuentaId);
    }

    public interface SerieComprobanteRepositorio extends JpaRepository<SerieComprobante, UUID> {
        List<SerieComprobante> findAllByOrderBySerieAsc();

        boolean existsBySerie(String serie);

        Optional<SerieComprobante> findBySedeIdAndTipoAndActivaTrue(UUID sedeId, String tipo);

        /** La serie activa de la sede y el tipo, con su fila bloqueada hasta el fin de la transacción. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select s from SerieComprobante s where s.sedeId = ?1 and s.tipo = ?2 and s.activa = true")
        Optional<SerieComprobante> activaBloqueada(UUID sedeId, String tipo);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select s from SerieComprobante s where s.id = ?1")
        Optional<SerieComprobante> paraActualizar(UUID id);

        /** Si la serie ya tiene comprobantes emitidos. */
        @Query(nativeQuery = true, value = "SELECT EXISTS (SELECT 1 FROM comprobante WHERE serie = ?1)")
        boolean enUso(String serie);
    }

    public interface SedeFacturacionRepositorio extends JpaRepository<SedeFacturacion, UUID> {
    }
}
