package pe.gestion.auth.control;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Los enlaces de una persona se leen y cambian con su turno tomado (SesionesPersona). */
public interface EnlaceContrasenaRepositorio extends JpaRepository<EnlaceContrasena, UUID> {

    /** Dueña del enlace, para tomar su turno antes de leerlo. */
    @Query("select e.usuarioId from EnlaceContrasena e where e.hashToken = ?1")
    Optional<UUID> usuarioDe(String hashToken);

    Optional<EnlaceContrasena> findByHashToken(String hashToken);

    @Query("select e from EnlaceContrasena e where e.usuarioId = ?1 and e.usadoEn is null and e.anuladoEn is null")
    List<EnlaceContrasena> abiertos(UUID usuarioId);

    /** Enlace que no se pudo enviar: nadie lo tiene, así que no cuenta para el máximo. */
    @Modifying
    @Query("delete from EnlaceContrasena e where e.id = ?1 and e.usadoEn is null")
    void descartar(UUID id);

    /** Enlaces de recuperación de la cuenta desde ese momento, los haya pedido quien los haya pedido. */
    @Query("select count(e) from EnlaceContrasena e where e.usuarioId = ?1 and e.creadoEn > ?2 and e.origen <> 'ACCESO'")
    long recuperacionesDesde(UUID usuarioId, OffsetDateTime desde);

    /** De esas cuentas, las que tienen un enlace de primer acceso sin usar ni anular, aunque haya vencido. */
    @Query("select e.usuarioId from EnlaceContrasena e where e.usuarioId in ?1 and e.usadoEn is null "
            + "and e.anuladoEn is null and e.origen = 'ACCESO'")
    Set<UUID> conEnlaceAbierto(Collection<UUID> usuariosIds);
}
