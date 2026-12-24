package pe.gestion.auth.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "token_renovacion", schema = "auth")
public class TokenRenovacion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID usuarioId;
    private UUID empresaId;
    private String hash;
    private UUID familia;
    private boolean usado;
    private boolean revocado;
    private OffsetDateTime expiraEn;
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    protected TokenRenovacion() {}

    public TokenRenovacion(UUID usuarioId, UUID empresaId, String hash, UUID familia, OffsetDateTime expiraEn) {
        this.usuarioId = usuarioId;
        this.empresaId = empresaId;
        this.hash = hash;
        this.familia = familia;
        this.expiraEn = expiraEn;
    }

    public UUID getId() { return id; }
    public UUID getUsuarioId() { return usuarioId; }
    public UUID getEmpresaId() { return empresaId; }
    public UUID getFamilia() { return familia; }
    public boolean isUsado() { return usado; }
    public boolean isRevocado() { return revocado; }
    public OffsetDateTime getExpiraEn() { return expiraEn; }
    public void marcarUsado() { this.usado = true; }
}
