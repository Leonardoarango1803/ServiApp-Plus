package pe.gestion.notificaciones.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Estado de un aviso para un usuario: leído y descartado. */
@Entity
@Table(name = "aviso_usuario")
public class AvisoUsuario {

    @Id
    private UUID id = UUID.randomUUID();
    private UUID avisoId;
    private UUID usuarioId;
    private OffsetDateTime leidoEn;
    private OffsetDateTime descartadoEn;

    public UUID getId() { return id; }
    public UUID getAvisoId() { return avisoId; }
    public void setAvisoId(UUID avisoId) { this.avisoId = avisoId; }
    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public OffsetDateTime getLeidoEn() { return leidoEn; }
    public void setLeidoEn(OffsetDateTime leidoEn) { this.leidoEn = leidoEn; }
    public OffsetDateTime getDescartadoEn() { return descartadoEn; }
    public void setDescartadoEn(OffsetDateTime descartadoEn) { this.descartadoEn = descartadoEn; }
}
