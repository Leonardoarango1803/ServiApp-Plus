package pe.gestion.plataforma.control;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositorios de la base de control de la plataforma. */
public final class Repositorios {

    private Repositorios() {}

    public interface EmpresaRepositorio extends JpaRepository<Empresa, UUID> {
        /** Si alguna empresa con un estado distinto del indicado (ELIMINADA) tiene ese RUC verificado. */
        boolean existsByRucAndRucVerificadoTrueAndEstadoNot(String ruc, Empresa.Estado estado);

        /** Empresas no ELIMINADA cuyo RUC comparten con otra empresa no ELIMINADA, ordenadas por RUC y registro. */
        @Query("select e from Empresa e where e.estado <> pe.gestion.plataforma.control.Empresa.Estado.ELIMINADA "
                + "and e.ruc in (select r.ruc from Empresa r "
                + "where r.estado <> pe.gestion.plataforma.control.Empresa.Estado.ELIMINADA "
                + "group by r.ruc having count(r) > 1) order by e.ruc, e.creadoEn, e.id")
        List<Empresa> conRucRepetido();

        List<Empresa> findByEnMantenimientoTrue();

        List<Empresa> findByEstadoIn(Collection<Empresa.Estado> estados);

        @Query("select e from Empresa e where e.estado = pe.gestion.plataforma.control.Empresa.Estado.ACTIVA "
                + "and e.venceEn is not null and e.venceEn < ?1")
        List<Empresa> vencidasAl(LocalDate hoy);

        /** Serializa los registros públicos hasta el fin de la transacción, para respetar el tope en paralelo. */
        @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(7340117)", nativeQuery = true)
        Integer bloquearRegistrosPublicos();

        @Query("select count(e) from Empresa e where e.origen = 'REGISTRO' and e.creadoEn > ?1")
        long registrosPublicosDesde(java.time.OffsetDateTime desde);

        @Query("select min(e.creadoEn) from Empresa e where e.origen = 'REGISTRO' and e.creadoEn > ?1")
        java.time.OffsetDateTime primerRegistroPublicoDesde(java.time.OffsetDateTime desde);

        @Query("select count(e) from Empresa e where e.origen = 'REGISTRO' and e.huellaIpRegistro = ?1 "
                + "and e.creadoEn > ?2")
        long registrosPublicosDeIpDesde(String huellaIp, java.time.OffsetDateTime desde);

        @Query("select min(e.creadoEn) from Empresa e where e.origen = 'REGISTRO' and e.huellaIpRegistro = ?1 "
                + "and e.creadoEn > ?2")
        java.time.OffsetDateTime primerRegistroPublicoDeIpDesde(String huellaIp, java.time.OffsetDateTime desde);

        @Query("select count(e) from Empresa e where e.origen = 'REGISTRO' and e.huellaCorreoRegistro = ?1 "
                + "and e.creadoEn > ?2")
        long registrosPublicosDeCorreoDesde(String huellaCorreo, java.time.OffsetDateTime desde);

        @Query("select min(e.creadoEn) from Empresa e where e.origen = 'REGISTRO' and e.huellaCorreoRegistro = ?1 "
                + "and e.creadoEn > ?2")
        java.time.OffsetDateTime primerRegistroPublicoDeCorreoDesde(String huellaCorreo,
                                                                    java.time.OffsetDateTime desde);

        /** Borra las huellas de los registros públicos de antes de {@code hasta}: solo sirven para el tope de 24 h. */
        @Modifying
        @Query("update Empresa e set e.huellaIpRegistro = null, e.huellaCorreoRegistro = null "
                + "where e.origen = 'REGISTRO' and e.creadoEn <= ?1 "
                + "and (e.huellaIpRegistro is not null or e.huellaCorreoRegistro is not null)")
        int borrarHuellasDeRegistroHasta(java.time.OffsetDateTime hasta);
    }

    public interface PlanRepositorio extends JpaRepository<Plan, UUID> {
        Optional<Plan> findByCodigo(String codigo);
    }

    public interface ModuloRepositorio extends JpaRepository<Modulo, String> {
    }

    public interface EmpresaModuloRepositorio extends JpaRepository<EmpresaModulo, EmpresaModulo.Clave> {
        List<EmpresaModulo> findByEmpresaId(UUID empresaId);

        @Modifying
        @Query("delete from EmpresaModulo m where m.empresaId = ?1 and m.origen = ?2")
        void eliminarPorOrigen(UUID empresaId, String origen);
    }

    public interface EmpresaEsquemaRepositorio extends JpaRepository<EmpresaEsquema, UUID> {
    }

    public interface TrabajoRepositorio extends JpaRepository<TrabajoAprovisionamiento, UUID> {
        @Query(value = "SELECT id FROM plataforma.trabajo_aprovisionamiento WHERE estado = 'PENDIENTE' "
                + "ORDER BY prioridad DESC, creado_en, id LIMIT 1 FOR UPDATE SKIP LOCKED", nativeQuery = true)
        Optional<UUID> siguientePendiente();

        Optional<TrabajoAprovisionamiento> findFirstByEmpresaIdOrderByCreadoEnDesc(UUID empresaId);

        /** Empresas cuyo administrador inicial es esa cuenta. */
        @Query("SELECT DISTINCT t.empresaId FROM TrabajoAprovisionamiento t WHERE t.administrador = :administrador")
        List<UUID> empresasDe(@Param("administrador") UUID administrador);
    }

    public interface ParametroGlobalRepositorio extends JpaRepository<ParametroGlobal, String> {
    }

    public interface ParametroGlobalHistorialRepositorio extends JpaRepository<ParametroGlobalHistorial, UUID> {
        List<ParametroGlobalHistorial> findByCodigoOrderByFechaAsc(String codigo);
    }

    public interface ListaValorGlobalRepositorio extends JpaRepository<ListaValorGlobal, UUID> {
        @Query("select l from ListaValorGlobal l where l.rubro is null or l.rubro = ?1 order by l.lista, l.orden")
        List<ListaValorGlobal> paraRubro(String rubro);
    }

    public interface InconsistenciaRepositorio extends JpaRepository<InconsistenciaModulo, UUID> {
        List<InconsistenciaModulo> findByEmpresaId(UUID empresaId);
    }

    public interface RubroRepositorio extends JpaRepository<Rubro, String> {
    }
}
