package pe.gestion.auth.datos;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface RolRepositorio extends JpaRepository<Rol, UUID> {

    Optional<Rol> findByNombre(String nombre);

    /** Bloquea la fila del rol hasta el fin de la transacción. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Rol r where r.nombre = ?1")
    Optional<Rol> bloquearPorNombre(String nombre);

    /** De los roles indicados, los que tienen el permiso. */
    @Query("select r.id from Rol r join r.permisos p where r.id in ?1 and p = ?2")
    Set<UUID> conPermiso(Collection<UUID> ids, String permiso);

    /** Los roles de la persona en el orden en que se le dieron: el primero es el principal. */
    @Query("select r from Rol r, UsuarioRol ur where ur.rolId = r.id and ur.usuarioId = ?1 order by ur.orden")
    List<Rol> rolesDeUsuario(UUID usuarioId);
}
