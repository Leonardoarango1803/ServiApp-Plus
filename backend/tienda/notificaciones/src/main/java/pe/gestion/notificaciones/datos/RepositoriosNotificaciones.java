package pe.gestion.notificaciones.datos;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Repositorios de tributos, avisos, preferencias y envíos (base de la empresa). */
public final class RepositoriosNotificaciones {

    private RepositoriosNotificaciones() {}

    public interface RegimenRepositorio extends JpaRepository<RegimenTributario, UUID> {

        List<RegimenTributario> findByEstadoOrderByDesdeAsc(String estado);

        List<RegimenTributario> findAllByOrderByRegistradoEnAsc();
    }

    public interface PerfilRepositorio extends JpaRepository<PerfilTributario, Short> {}

    public interface DeclaracionRepositorio extends JpaRepository<Declaracion, UUID> {

        List<Declaracion> findByEstado(String estado);

        Optional<Declaracion> findByObligacionAndPeriodoAndEstado(String obligacion, String periodo, String estado);

        List<Declaracion> findByObligacionAndPeriodoOrderByRegistradoEnAsc(String obligacion, String periodo);

        @Query("select max(d.periodo) from Declaracion d where d.estado = 'VIGENTE' and d.obligacion <> 'RENTA_ANUAL'")
        Optional<String> ultimoPeriodoMensual();
    }

    public interface AvisoRepositorio extends JpaRepository<Aviso, UUID> {

        List<Aviso> findByEstado(String estado);

        @Query("select a from Aviso a where a.estado = 'ACTIVO' and a.fuente in ?1 and a.vencimiento <= ?2 "
                + "order by a.vencimiento asc, a.titulo asc")
        List<Aviso> activosDe(Collection<String> fuentes, LocalDate hasta);
    }

    public interface AvisoUsuarioRepositorio extends JpaRepository<AvisoUsuario, UUID> {

        Optional<AvisoUsuario> findByAvisoIdAndUsuarioId(UUID avisoId, UUID usuarioId);

        List<AvisoUsuario> findByUsuarioIdAndAvisoIdIn(UUID usuarioId, Collection<UUID> avisos);
    }

    public interface PreferenciaRepositorio extends JpaRepository<PreferenciaNotificacion, UUID> {

        @Query("select p from PreferenciaNotificacion p where p.correoActivo = true or p.whatsappActivo = true")
        List<PreferenciaNotificacion> conCanal();
    }

    public interface EnvioRepositorio extends JpaRepository<EnvioNotificacion, UUID> {

        Optional<EnvioNotificacion> findByUsuarioIdAndCanalAndFecha(UUID usuarioId, String canal, LocalDate fecha);

        List<EnvioNotificacion> findByFechaAndEstadoAndIntentosLessThan(LocalDate fecha, String estado, int intentos);

        boolean existsByFecha(LocalDate fecha);

        @Query("select e from EnvioNotificacion e where e.fecha between ?1 and ?2 order by e.fecha desc, e.registradoEn desc")
        List<EnvioNotificacion> entre(LocalDate desde, LocalDate hasta);

        @Query("select e from EnvioNotificacion e where e.usuarioId = ?1 and e.fecha between ?2 and ?3 "
                + "order by e.fecha desc, e.registradoEn desc")
        List<EnvioNotificacion> deUsuarioEntre(UUID usuarioId, LocalDate desde, LocalDate hasta);

        /** Reclama un envío: inserta la fila del día si no existe. Devuelve 1 solo a quien la insertó. */
        @Modifying
        @Query(value = "INSERT INTO envio_notificacion (id, usuario_id, canal, fecha, estado, intentos) "
                + "VALUES (?1, ?2, ?3, ?4, 'PENDIENTE', 0) ON CONFLICT (usuario_id, canal, fecha) DO NOTHING",
                nativeQuery = true)
        int reclamar(UUID id, UUID usuarioId, String canal, LocalDate fecha);
    }
}
