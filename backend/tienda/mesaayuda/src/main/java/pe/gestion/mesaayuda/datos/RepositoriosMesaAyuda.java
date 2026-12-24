package pe.gestion.mesaayuda.datos;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import pe.gestion.mesaayuda.datos.MesaAyuda.Adjunto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Canal;
import pe.gestion.mesaayuda.datos.MesaAyuda.Config;
import pe.gestion.mesaayuda.datos.MesaAyuda.Contacto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Conversacion;
import pe.gestion.mesaayuda.datos.MesaAyuda.ConversacionEtiqueta;
import pe.gestion.mesaayuda.datos.MesaAyuda.ConversacionEtiquetaId;
import pe.gestion.mesaayuda.datos.MesaAyuda.ConversacionEvento;
import pe.gestion.mesaayuda.datos.MesaAyuda.Etiqueta;
import pe.gestion.mesaayuda.datos.MesaAyuda.Horario;
import pe.gestion.mesaayuda.datos.MesaAyuda.HorarioId;
import pe.gestion.mesaayuda.datos.MesaAyuda.Mensaje;
import pe.gestion.mesaayuda.datos.MesaAyuda.Plantilla;
import pe.gestion.mesaayuda.datos.MesaAyuda.RespuestaRapida;
import pe.gestion.mesaayuda.datos.MesaAyuda.Ticket;
import pe.gestion.mesaayuda.datos.MesaAyuda.TicketEvento;

public final class RepositoriosMesaAyuda {

    private RepositoriosMesaAyuda() {}

    public interface CanalRepositorio extends JpaRepository<Canal, UUID> {
        List<Canal> findByEliminadoFalseOrderByCreadoEnAsc();

        Optional<Canal> findFirstByTipoAndActivoTrue(String tipo);

        Optional<Canal> findFirstByTipo(String tipo);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from MACanal c where c.id = ?1")
        Optional<Canal> paraActualizar(UUID id);
    }

    public interface ContactoRepositorio extends JpaRepository<Contacto, UUID> {
        Optional<Contacto> findByTelefono(String telefono);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from MAContacto c where c.id = ?1")
        Optional<Contacto> paraActualizar(UUID id);
    }

    public interface ConversacionRepositorio extends JpaRepository<Conversacion, UUID> {
        @Query("select c from MAConversacion c where c.contactoId = ?1 and c.canalId = ?2 and c.estado <> 'RESUELTA'")
        Optional<Conversacion> viva(UUID contactoId, UUID canalId);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from MAConversacion c where c.id = ?1")
        Optional<Conversacion> paraActualizar(UUID id);

        Optional<Conversacion> findByTokenChatHash(String hash);

        Optional<Conversacion> findByIdempotencia(String idempotencia);

        List<Conversacion> findByContactoIdOrderByPrimerMensajeEnDesc(UUID contactoId);

        /** Toma la conversación solo si sigue sin asignar; devuelve las filas cambiadas. */
        @Modifying(flushAutomatically = true, clearAutomatically = true)
        @Query("update MAConversacion c set c.asignadoA = ?2, c.actualizadoEn = ?3, c.version = c.version + 1 "
                + "where c.id = ?1 and c.asignadoA is null")
        int tomar(UUID id, UUID usuarioId, OffsetDateTime ahora);

        @Query("select c.id from MAConversacion c where c.estado = 'PENDIENTE' and c.pendienteDesde < ?1")
        List<UUID> pendientesAntesDe(OffsetDateTime limite);
    }

    public interface MensajeRepositorio extends JpaRepository<Mensaje, UUID> {
        List<Mensaje> findByConversacionIdOrderBySecuenciaAsc(UUID conversacionId);

        @Query("select m from MAMensaje m where m.conversacionId = ?1 and m.secuencia > ?2 and m.direccion <> 'NOTA' "
                + "order by m.secuencia")
        List<Mensaje> visiblesDespuesDe(UUID conversacionId, long secuencia);

        Optional<Mensaje> findByCanalIdAndIdExterno(UUID canalId, String idExterno);

        @Query("select m from MAMensaje m where m.conversacionId in ?1 order by m.secuencia")
        List<Mensaje> deConversaciones(Collection<UUID> conversaciones);

        @Query("select m from MAMensaje m where m.conversacionId = ?1 and m.direccion = 'SALIENTE' "
                + "and m.automatico = false and m.creadoEn >= ?2 order by m.creadoEn")
        List<Mensaje> salientesDesde(UUID conversacionId, OffsetDateTime desde);
    }

    public interface AdjuntoRepositorio extends JpaRepository<Adjunto, UUID> {
        List<Adjunto> findByMensajeIdIn(Collection<UUID> mensajes);

        @Query("select a.id from MAAdjunto a where (a.estado = 'PENDIENTE' or a.estado = 'FALLIDO') "
                + "and a.intentos < 3 and a.mediaId is not null")
        List<UUID> porDescargar();
    }

    public interface EtiquetaRepositorio extends JpaRepository<Etiqueta, UUID> {
        Optional<Etiqueta> findByNombreIgnoreCase(String nombre);

        List<Etiqueta> findAllByOrderByNombreAsc();
    }

    public interface ConversacionEtiquetaRepositorio
            extends JpaRepository<ConversacionEtiqueta, ConversacionEtiquetaId> {
        List<ConversacionEtiqueta> findByConversacionIdIn(Collection<UUID> conversaciones);

        List<ConversacionEtiqueta> findByEtiquetaId(UUID etiquetaId);
    }

    public interface ConversacionEventoRepositorio extends JpaRepository<ConversacionEvento, UUID> {
        List<ConversacionEvento> findByConversacionIdOrderByCreadoEnAsc(UUID conversacionId);
    }

    public interface RespuestaRapidaRepositorio extends JpaRepository<RespuestaRapida, UUID> {
        Optional<RespuestaRapida> findByAtajoIgnoreCase(String atajo);

        List<RespuestaRapida> findAllByOrderByAtajoAsc();
    }

    public interface PlantillaRepositorio extends JpaRepository<Plantilla, UUID> {
        Optional<Plantilla> findByNombreAndIdioma(String nombre, String idioma);

        List<Plantilla> findAllByOrderByNombreAsc();
    }

    public interface HorarioRepositorio extends JpaRepository<Horario, HorarioId> {
        List<Horario> findAllByOrderByDiaAscTramoAsc();
    }

    public interface ConfigRepositorio extends JpaRepository<Config, Short> {
        default Config actual() {
            return findById((short) 1).orElseThrow();
        }
    }

    public interface TicketRepositorio extends JpaRepository<Ticket, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select t from MATicket t where t.id = ?1")
        Optional<Ticket> paraActualizar(UUID id);

        List<Ticket> findByContactoIdOrderByCreadoEnDesc(UUID contactoId);

        @Query("select t from MATicket t where t.conversacionId = ?1 and t.estado in ('NUEVO', 'EN_PROCESO', 'EN_ESPERA') "
                + "and t.primeraRespuestaEn is null")
        List<Ticket> sinPrimeraRespuesta(UUID conversacionId);

        @Query("select t from MATicket t where t.estado in ('NUEVO', 'EN_PROCESO', 'EN_ESPERA')")
        List<Ticket> abiertos();

        @Query("select t.id from MATicket t where t.estado = 'RESUELTO' and t.resueltoEn < ?1")
        List<UUID> resueltosAntesDe(OffsetDateTime limite);
    }

    public interface TicketEventoRepositorio extends JpaRepository<TicketEvento, UUID> {
        List<TicketEvento> findByTicketIdOrderByCreadoEnAsc(UUID ticketId);
    }
}
