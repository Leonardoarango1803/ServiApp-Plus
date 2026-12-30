package pe.gestion.auth.control;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface TokenRenovacionRepositorio extends JpaRepository<TokenRenovacion, UUID> {

    Optional<TokenRenovacion> findByHash(String hash);

    /** Persona dueña del token, para tomar su turno antes de leerlo. */
    @Query("select t.usuarioId from TokenRenovacion t where t.hash = ?1")
    Optional<UUID> usuarioDe(String hash);

    /** Familia del token, sin cargarlo: se lee recién con la familia bloqueada. */
    @Query("select t.familia from TokenRenovacion t where t.hash = ?1")
    Optional<UUID> familiaDe(String hash);

    /** Turno de la familia hasta el fin de la transacción: una renovación y un cierre no se mezclan. */
    @Query(value = "select cast(pg_advisory_xact_lock(hashtextextended(concat('SESION:', ?1), 0)) as text)",
            nativeQuery = true)
    String bloquearFamilia(String familia);

    @Modifying
    @Query("update TokenRenovacion t set t.revocado = true where t.familia = ?1")
    int revocarFamilia(UUID familia);

    @Modifying
    @Query("update TokenRenovacion t set t.revocado = true where t.usuarioId = ?1 and t.revocado = false")
    int revocarDeUsuario(UUID usuarioId);

    @Modifying
    @Query("update TokenRenovacion t set t.revocado = true "
            + "where t.usuarioId = ?1 and t.empresaId = ?2 and t.revocado = false")
    int revocarDeUsuarioEnEmpresa(UUID usuarioId, UUID empresaId);

    @Modifying
    @Query("update TokenRenovacion t set t.revocado = true where t.empresaId = ?1 and t.revocado = false")
    int revocarDeEmpresa(UUID empresaId);
}
