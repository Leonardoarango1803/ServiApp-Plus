package pe.gestion.plataforma.control;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Repositorios de respaldos, restauraciones, exportaciones y bajas. */
public final class RepositoriosRespaldos {

    private RepositoriosRespaldos() {}

    public interface RespaldoRepositorio extends JpaRepository<Respaldo, UUID> {
        List<Respaldo> findByEmpresaIdOrderByCreadoEnDesc(UUID empresaId);

        List<Respaldo> findByEmpresaId(UUID empresaId);

        Optional<Respaldo> findByIdAndEmpresaId(UUID id, UUID empresaId);

        boolean existsByEmpresaIdAndEstado(UUID empresaId, String estado);

        @Query("select r.id from Respaldo r where r.estado = 'EN_CURSO' and r.iniciadoEn is null "
                + "order by r.creadoEn")
        List<UUID> pendientes();

        List<Respaldo> findByEstadoAndIniciadoEnIsNotNull(String estado);

        /** El siguiente en cola, bloqueado para este ejecutor; otro ejecutor salta al siguiente. */
        @Query(value = "SELECT * FROM plataforma.respaldo WHERE estado = 'EN_CURSO' AND iniciado_en IS NULL "
                + "ORDER BY creado_en LIMIT 1 FOR UPDATE SKIP LOCKED", nativeQuery = true)
        Optional<Respaldo> siguientePendiente();

        @Query("select r from Respaldo r where r.empresaId = ?1 and r.estado = 'COMPLETADO' order by r.creadoEn desc")
        List<Respaldo> completadosDe(UUID empresaId);

        @Query("select count(r) > 0 from Respaldo r where r.empresaId = ?1 and r.tipo = 'AUTOMATICO' and r.dia = ?2 "
                + "and r.estado in ('EN_CURSO', 'COMPLETADO')")
        boolean tieneAutomaticoDelDia(UUID empresaId, LocalDate dia);

        @Query("select r from Respaldo r where r.empresaId = ?1 order by r.creadoEn desc limit 1")
        Optional<Respaldo> ultimoDe(UUID empresaId);
    }

    public interface RestauracionRepositorio extends JpaRepository<Restauracion, UUID> {
        List<Restauracion> findByEmpresaIdOrderByCreadoEnDesc(UUID empresaId);

        List<Restauracion> findByEmpresaId(UUID empresaId);

        boolean existsByEmpresaIdAndEstado(UUID empresaId, String estado);

        boolean existsByRespaldoIdAndEstado(UUID respaldoId, String estado);

        @Query("select r.id from Restauracion r where r.estado = 'EN_CURSO' and r.iniciadoEn is null "
                + "order by r.creadoEn")
        List<UUID> pendientes();

        List<Restauracion> findByEstado(String estado);

        @Query(value = "SELECT * FROM plataforma.restauracion WHERE estado = 'EN_CURSO' AND iniciado_en IS NULL "
                + "ORDER BY creado_en LIMIT 1 FOR UPDATE SKIP LOCKED", nativeQuery = true)
        Optional<Restauracion> siguientePendiente();

        @Query("select r from Restauracion r where r.estado = 'COMPLETADA' and r.anteriorEliminadaEn is null "
                + "and r.baseAnterior is not null and r.terminadoEn < ?1")
        List<Restauracion> anterioresVencidas(OffsetDateTime antesDe);
    }

    public interface ExportacionRepositorio extends JpaRepository<ExportacionDatos, UUID> {
        List<ExportacionDatos> findByEmpresaIdOrderByCreadoEnDesc(UUID empresaId);

        List<ExportacionDatos> findByEmpresaId(UUID empresaId);

        Optional<ExportacionDatos> findByIdAndEmpresaId(UUID id, UUID empresaId);

        @Query("select e.id from ExportacionDatos e where e.estado = 'PENDIENTE' order by e.creadoEn")
        List<UUID> pendientes();

        List<ExportacionDatos> findByEstado(String estado);

        @Query(value = "SELECT * FROM plataforma.exportacion_datos WHERE estado = 'PENDIENTE' "
                + "ORDER BY creado_en LIMIT 1 FOR UPDATE SKIP LOCKED", nativeQuery = true)
        Optional<ExportacionDatos> siguientePendiente();

        @Query("select e from ExportacionDatos e where e.estado = 'LISTA' and e.venceEn < ?1")
        List<ExportacionDatos> vencidas(OffsetDateTime ahora);
    }

    public interface DescargaRepositorio extends JpaRepository<ExportacionDescarga, UUID> {
        long countByExportacionId(UUID exportacionId);
    }

    public interface BajaRepositorio extends JpaRepository<BajaEmpresa, UUID> {
        Optional<BajaEmpresa> findByEmpresaIdAndEstado(UUID empresaId, String estado);

        @Query("select b from BajaEmpresa b where b.estado = 'VIGENTE' and b.eliminarDesde <= ?1")
        List<BajaEmpresa> porEliminar(LocalDate hoy);

        @Query("select b from BajaEmpresa b where b.empresaId = ?1 order by b.fecha desc limit 1")
        Optional<BajaEmpresa> ultimaDe(UUID empresaId);
    }
}
