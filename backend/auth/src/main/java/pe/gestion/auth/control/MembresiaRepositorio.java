package pe.gestion.auth.control;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MembresiaRepositorio extends JpaRepository<Membresia, Membresia.Clave> {

    List<Membresia> findByUsuarioIdAndActivoTrue(UUID usuarioId);

    List<Membresia> findByEmpresaId(UUID empresaId);

    @Query("select m.usuarioId from Membresia m where m.empresaId = ?1 and m.activo = true")
    List<UUID> usuariosActivos(UUID empresaId);

    long countByEmpresaIdAndActivoTrue(UUID empresaId);

    long countByEmpresaIdAndPendienteTrue(UUID empresaId);

    /**
     * Sube la versión con una sola sentencia, para que dos cambios simultáneos no se pisen: los tokens de empresa
     * emitidos antes dejan de servir.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Membresia m set m.version = m.version + 1 where m.empresaId = ?2 and m.usuarioId in ?1")
    int subirVersion(java.util.Collection<UUID> usuariosIds, UUID empresaId);

    /** Bloqueo de la transacción por una clave de texto, en la base de control. */
    @Query(value = "select cast(pg_advisory_xact_lock(hashtextextended(?1, 0)) as text)", nativeQuery = true)
    String bloquear(String clave);
}
