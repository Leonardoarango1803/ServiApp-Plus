package pe.gestion.caja.datos;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public final class RepositoriosCaja {

    private RepositoriosCaja() {}

    public interface CajaRepositorio extends JpaRepository<Caja, UUID> {
        boolean existsBySedeIdAndCodigo(UUID sedeId, String codigo);

        List<Caja> findBySedeIdOrderByCodigoAsc(UUID sedeId);

        List<Caja> findAllByOrderByCodigoAsc();
    }

    public interface SesionRepositorio extends JpaRepository<CajaSesion, UUID> {
        Optional<CajaSesion> findByCajaIdAndEstado(UUID cajaId, String estado);

        Optional<CajaSesion> findByUsuarioIdAndSedeIdAndEstado(UUID usuarioId, UUID sedeId, String estado);

        List<CajaSesion> findBySedeIdAndEstado(UUID sedeId, String estado);

        /** Sesiones abiertas de la sede que recibieron un ingreso de la operación indicada. */
        @Query("select s from CajaSesion s where s.sedeId = ?1 and s.estado = 'ABIERTA' and exists (select 1 "
                + "from CajaMovimiento m where m.sesionId = s.id and m.tipo = 'INGRESO' and m.referenciaId = ?2)")
        List<CajaSesion> abiertasConIngreso(UUID sedeId, UUID referenciaId);

        long countBySedeIdAndEstado(UUID sedeId, String estado);

        /** Solo la sede, sin cargar la sesión: así la lectura con bloqueo que sigue trae su estado vigente. */
        @org.springframework.data.jpa.repository.Query("select s.sedeId from CajaSesion s where s.id = ?1")
        Optional<UUID> sedeDe(UUID id);

        /** [sede, suma de diferencias] de los cierres con fecha en el rango. */
        @org.springframework.data.jpa.repository.Query("""
                select s.sedeId, coalesce(sum(s.diferencia), 0) from CajaSesion s
                 where s.estado = 'CERRADA' and s.fecha between ?1 and ?2 group by s.sedeId""")
        List<Object[]> diferenciasPorSede(java.time.LocalDate desde, java.time.LocalDate hasta);

        List<CajaSesion> findByEstado(String estado);

        Optional<CajaSesion> findFirstByCajaIdAndEstadoOrderByCerradaEnDesc(UUID cajaId, String estado);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select s from CajaSesion s where s.id = ?1")
        Optional<CajaSesion> bloquear(UUID id);

        List<CajaSesion> findByFechaBetweenOrderByFechaDescAbiertaEnDesc(LocalDate desde, LocalDate hasta);
    }

    public interface MovimientoRepositorio extends JpaRepository<CajaMovimiento, UUID> {
        List<CajaMovimiento> findBySesionIdOrderByFechaHoraAsc(UUID sesionId);

        boolean existsByCategoriaAndTipo(String categoria, String tipo);

        boolean existsByMedioPago(String medioPago);

        /** Egresos de una naturaleza a nombre del empleado en la sede y el rango, excluyendo un origen: [id, fecha, monto]. */
        @Query("select m.id, s.fecha, m.monto from CajaMovimiento m, CajaSesion s where m.sesionId = s.id "
                + "and s.sedeId = ?1 and m.empleadoId = ?2 and s.fecha between ?3 and ?4 and m.tipo = 'EGRESO' "
                + "and m.naturaleza = ?5 and m.origen <> ?6 order by s.fecha, m.fechaHora")
        List<Object[]> pagosPersonal(UUID sedeId, UUID empleadoId, LocalDate desde, LocalDate hasta, String naturaleza,
                                     String origenExcluido);
    }

    public interface ConteoRepositorio extends JpaRepository<CajaConteo, UUID> {
        List<CajaConteo> findBySesionIdOrderByOrdenAsc(UUID sesionId);

        Optional<CajaConteo> findFirstBySesionIdOrderByOrdenDesc(UUID sesionId);
    }

    public interface FondoRepositorio extends JpaRepository<FondoGuardado, UUID> {
        Optional<FondoGuardado> findBySedeId(UUID sedeId);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select f from FondoGuardado f where f.sedeId = ?1")
        Optional<FondoGuardado> bloquear(UUID sedeId);
    }

    public interface ApartadoRepositorio extends JpaRepository<FondoApartado, UUID> {
        List<FondoApartado> findBySedeIdOrderByCreadoEnAsc(UUID sedeId);
    }

    public interface FondoMovimientoRepositorio extends JpaRepository<FondoMovimiento, UUID> {
        List<FondoMovimiento> findBySedeIdAndFechaBetweenOrderByRegistradoEnAsc(UUID sedeId, LocalDate desde,
                                                                                LocalDate hasta);

        List<FondoMovimiento> findBySedeIdOrderByRegistradoEnAsc(UUID sedeId);

        boolean existsByApartadoIdAndFechaAndTipoIn(UUID apartadoId, LocalDate fecha, List<String> tipos);

        boolean existsByCategoriaAndTipo(String categoria, String tipo);
    }
}
