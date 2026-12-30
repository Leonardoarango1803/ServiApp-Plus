package pe.gestion.auth.control;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Los enlaces de una persona se leen y cambian con su turno tomado (SesionesPersona). */
public interface EnlaceContrasenaRepositorio extends JpaRepository<EnlaceContrasena, UUID> {

    /** Dueña del enlace, para tomar su turno antes de leerlo. */
    @Query("select e.usuarioId from EnlaceContrasena e where e.hashToken = ?1")
    Optional<UUID> usuarioDe(String hashToken);

    Optional<EnlaceContrasena> findByHashToken(String hashToken);

    @Query("select e from EnlaceContrasena e where e.usuarioId = ?1 and e.usadoEn is null and e.anuladoEn is null")
    List<EnlaceContrasena> abiertos(UUID usuarioId);

    /** De esas cuentas, las que tienen un enlace sin usar ni anular, aunque haya vencido. */
    @Query("select e.usuarioId from EnlaceContrasena e where e.usuarioId in ?1 and e.usadoEn is null "
            + "and e.anuladoEn is null")
    Set<UUID> conEnlaceAbierto(Collection<UUID> usuariosIds);
}
