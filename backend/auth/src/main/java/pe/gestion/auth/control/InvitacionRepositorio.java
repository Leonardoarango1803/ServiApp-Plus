package pe.gestion.auth.control;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface InvitacionRepositorio extends JpaRepository<Invitacion, UUID> {

    /** La invitación del token, bloqueada para que dos aceptaciones simultáneas no la usen dos veces. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invitacion i where i.hashToken = ?1")
    Optional<Invitacion> buscarParaAceptar(String hashToken);

    /** La invitación del token, solo para verla. */
    Optional<Invitacion> findByHashToken(String hashToken);

    @Query("select i from Invitacion i where i.usuarioId = ?1 and i.empresaId = ?2 "
            + "and i.usadaEn is null and i.anuladaEn is null")
    List<Invitacion> abiertas(UUID usuarioId, UUID empresaId);

    Optional<Invitacion> findFirstByUsuarioIdAndEmpresaIdOrderByCreadaEnDesc(UUID usuarioId, UUID empresaId);
}
