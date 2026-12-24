package pe.gestion.auth.datos;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RolRepositorio extends JpaRepository<Rol, UUID> {

    Optional<Rol> findByNombre(String nombre);

    @Query("select r from Rol r where r.id in (select ur.rolId from UsuarioRol ur where ur.usuarioId = ?1)")
    List<Rol> rolesDeUsuario(UUID usuarioId);
}
