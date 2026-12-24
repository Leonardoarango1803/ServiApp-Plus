package pe.gestion.notificaciones.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Perfil tributario de la empresa (una sola fila). */
@Entity
@Table(name = "perfil_tributario")
public class PerfilTributario {

    @Id
    private Short id = 1;
    private boolean buenContribuyente;
    private boolean plame;
    private UUID usuarioId;
    private OffsetDateTime actualizadoEn = OffsetDateTime.now();

    public Short getId() { return id; }
    public boolean isBuenContribuyente() { return buenContribuyente; }
    public void setBuenContribuyente(boolean buenContribuyente) { this.buenContribuyente = buenContribuyente; }
    public boolean isPlame() { return plame; }
    public void setPlame(boolean plame) { this.plame = plame; }
    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public OffsetDateTime getActualizadoEn() { return actualizadoEn; }
    public void setActualizadoEn(OffsetDateTime actualizadoEn) { this.actualizadoEn = actualizadoEn; }
}
