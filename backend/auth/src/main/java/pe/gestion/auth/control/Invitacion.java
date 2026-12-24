package pe.gestion.auth.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Enlace de un solo uso para unirse a una empresa; guarda solo la huella del token. */
@Entity
@Table(name = "invitacion", schema = "auth")
public class Invitacion {

    @Id
    private UUID id = UUID.randomUUID();
    private UUID usuarioId;
    private UUID empresaId;
    private String hashToken;
    private OffsetDateTime expiraEn;
    private OffsetDateTime usadaEn;
    private OffsetDateTime anuladaEn;
    private UUID creadaPor;
    /** Nombre que escribió quien invita; la empresa lo ve mientras la invitación está pendiente. */
    private String nombre;
    private OffsetDateTime creadaEn = OffsetDateTime.now();

    protected Invitacion() {}

    public Invitacion(UUID usuarioId, UUID empresaId, String hashToken, OffsetDateTime expiraEn, UUID creadaPor,
                      String nombre) {
        this.nombre = nombre;
        this.usuarioId = usuarioId;
        this.empresaId = empresaId;
        this.hashToken = hashToken;
        this.expiraEn = expiraEn;
        this.creadaPor = creadaPor;
    }

    public boolean vigente(OffsetDateTime ahora) {
        return usadaEn == null && anuladaEn == null && expiraEn.isAfter(ahora);
    }

    public void usar(OffsetDateTime ahora) { this.usadaEn = ahora; }
    public void anular(OffsetDateTime ahora) { this.anuladaEn = ahora; }

    public UUID getId() { return id; }
    public UUID getUsuarioId() { return usuarioId; }
    public UUID getEmpresaId() { return empresaId; }
    public OffsetDateTime getExpiraEn() { return expiraEn; }
    public String getNombre() { return nombre; }
    public OffsetDateTime getCreadaEn() { return creadaEn; }
}
