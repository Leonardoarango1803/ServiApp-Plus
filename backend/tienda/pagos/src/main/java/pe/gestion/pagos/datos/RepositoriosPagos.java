package pe.gestion.pagos.datos;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import pe.gestion.pagos.datos.Pagos.Cobro;
import pe.gestion.pagos.datos.Pagos.CobroEvento;
import pe.gestion.pagos.datos.Pagos.CuentaPasarela;
import pe.gestion.pagos.datos.Pagos.Reembolso;

public final class RepositoriosPagos {

    private RepositoriosPagos() {}

    public interface CuentaRepositorio extends JpaRepository<CuentaPasarela, UUID> {
        List<CuentaPasarela> findByEliminadaFalseOrderByCreadoEnAsc();

        Optional<CuentaPasarela> findByModoAndActivaTrue(String modo);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from PGCuentaPasarela c where c.id = ?1")
        Optional<CuentaPasarela> paraActualizar(UUID id);
    }

    public interface CobroRepositorio extends JpaRepository<Cobro, UUID> {
        Optional<Cobro> findByPedidoRef(String pedidoRef);

        Optional<Cobro> findByPasarelaAndIdExterno(String pasarela, String idExterno);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from PGCobro c where c.id = ?1")
        Optional<Cobro> paraActualizar(UUID id);

        boolean existsByCuentaIdAndEstadoIn(UUID cuentaId, Collection<String> estados);

        /** Cobros en los estados dados sin cambios desde la fecha, o cobros abiertos ya vencidos. */
        @Query("select c.id from PGCobro c where (c.estado in ?1 and c.actualizadoEn < ?2) "
                + "or (c.estado in ?3 and c.venceEn < ?4)")
        List<UUID> porConsultar(Collection<String> estados, OffsetDateTime sinCambioDesde,
                                Collection<String> abiertos, OffsetDateTime ahora);

        List<Cobro> findByEstado(String estado);

        @Query("select c from PGCobro c where c.creadoEn >= ?1 and c.creadoEn < ?2 order by c.creadoEn")
        List<Cobro> creadosEntre(OffsetDateTime desde, OffsetDateTime hasta);
    }

    public interface CobroEventoRepositorio extends JpaRepository<CobroEvento, UUID> {
        List<CobroEvento> findByCobroIdOrderByRecibidoEnAsc(UUID cobroId);
    }

    public interface ReembolsoRepositorio extends JpaRepository<Reembolso, UUID> {
        List<Reembolso> findByCobroIdOrderByRegistradoEnAsc(UUID cobroId);

        Optional<Reembolso> findByCobroIdAndResultado(UUID cobroId, String resultado);

        @Query("select r.id from PGReembolso r where r.resultado = 'PENDIENTE' and r.registradoEn < ?1 "
                + "order by r.registradoEn")
        List<UUID> pendientesAntesDe(OffsetDateTime limite);

        List<Reembolso> findByResultadoAndRegistradoEnBefore(String resultado, OffsetDateTime limite);

        @Query("select count(r) > 0 from PGReembolso r, PGCobro c where c.id = r.cobroId and c.cuentaId = ?1 "
                + "and r.resultado = 'PENDIENTE'")
        boolean pendientesDeCuenta(UUID cuentaId);

        List<Reembolso> findByCobroIdIn(Collection<UUID> cobros);

        @Query("select r from PGReembolso r where r.resultado = 'EXITOSO' and r.registradoEn >= ?1 "
                + "and r.registradoEn < ?2")
        List<Reembolso> exitososEntre(OffsetDateTime desde, OffsetDateTime hasta);
    }
}
