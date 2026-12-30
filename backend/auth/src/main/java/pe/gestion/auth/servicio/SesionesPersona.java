package pe.gestion.auth.servicio;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import pe.gestion.auth.control.TokenRenovacionRepositorio;
import pe.gestion.auth.control.Usuario;

/**
 * Turno de una persona: entrar, elegir empresa, renovar, cambiar su cuenta y cerrar todas sus sesiones van una después
 * de la otra. El turno es la fila de su cuenta, hasta el fin de la transacción de control.
 * <p>
 * Orden de bloqueos: cuenta y después familia de tokens. Quien toma la familia no pide ya la cuenta.
 */
@Component
public class SesionesPersona {

    @PersistenceContext(unitName = "control")
    private EntityManager em;

    private final TokenRenovacionRepositorio tokens;

    SesionesPersona(TokenRenovacionRepositorio tokens) {
        this.tokens = tokens;
    }

    /**
     * Toma el turno y devuelve la cuenta como quedó tras la operación anterior, también si ya se había leído. Va antes
     * de cambiar la cuenta: releerla descarta lo que no se haya guardado.
     */
    public Optional<Usuario> tomarTurno(UUID usuarioId) {
        Usuario usuario = em.find(Usuario.class, usuarioId);
        if (usuario == null) {
            return Optional.empty();
        }
        em.refresh(usuario, LockModeType.PESSIMISTIC_WRITE);
        return Optional.of(usuario);
    }

    /** Cierra todas las sesiones de la persona, también la que se esté abriendo o renovando. */
    public void cerrarTodas(UUID usuarioId) {
        bloquear(usuarioId);
        tokens.revocarDeUsuario(usuarioId);
    }

    /** Cierra las sesiones de la persona en una empresa. */
    public void cerrarEnEmpresa(UUID usuarioId, UUID empresaId) {
        bloquear(usuarioId);
        tokens.revocarDeUsuarioEnEmpresa(usuarioId, empresaId);
    }

    /** El mismo turno sin releer la cuenta, que puede tener cambios por guardar. */
    private void bloquear(UUID usuarioId) {
        em.createNativeQuery("SELECT 1 FROM auth.usuario WHERE id = ?1 FOR NO KEY UPDATE").setParameter(1, usuarioId)
                .getResultList();
    }
}
