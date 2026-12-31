package pe.gestion.auth.datos;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UsuarioRolRepositorio extends JpaRepository<UsuarioRol, UsuarioRol.Clave> {

    List<UsuarioRol> findByUsuarioId(UUID usuarioId);

    /** Los ids de los roles en orden, sin cargar las filas: luego se borran con una sentencia. */
    @Query("select ur.rolId from UsuarioRol ur where ur.usuarioId = ?1 order by ur.orden")
    List<UUID> rolesEnOrden(UUID usuarioId);

    @Query("select ur.usuarioId from UsuarioRol ur where ur.rolId = ?1")
    List<UUID> usuariosConRol(UUID rolId);

    @Modifying
    @Query("delete from UsuarioRol ur where ur.usuarioId = ?1")
    void eliminarDeUsuario(UUID usuarioId);
}
