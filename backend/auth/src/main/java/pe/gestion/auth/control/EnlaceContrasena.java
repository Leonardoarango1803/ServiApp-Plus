package pe.gestion.auth.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Enlace de un solo uso para crear la contraseña; guarda solo la huella del token. */
@Entity
@Table(name = "enlace_contrasena", schema = "auth")
public class EnlaceContrasena {

    @Id
    private UUID id = UUID.randomUUID();
    private UUID usuarioId;
    private String hashToken;
    private OffsetDateTime expiraEn;
    private OffsetDateTime usadoEn;
    private OffsetDateTime anuladoEn;
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    protected EnlaceContrasena() {}

    public EnlaceContrasena(UUID usuarioId, String hashToken, OffsetDateTime expiraEn) {
        this.usuarioId = usuarioId;
        this.hashToken = hashToken;
        this.expiraEn = expiraEn;
    }

    public boolean vigente(OffsetDateTime ahora) {
        return usadoEn == null && anuladoEn == null && expiraEn.isAfter(ahora);
    }

    public void usar(OffsetDateTime ahora) { this.usadoEn = ahora; }
    public void anular(OffsetDateTime ahora) { this.anuladoEn = ahora; }

    public UUID getId() { return id; }
    public UUID getUsuarioId() { return usuarioId; }
}
