package pe.gestion.auth.control;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface TokenRenovacionRepositorio extends JpaRepository<TokenRenovacion, UUID> {

    Optional<TokenRenovacion> findByHash(String hash);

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
