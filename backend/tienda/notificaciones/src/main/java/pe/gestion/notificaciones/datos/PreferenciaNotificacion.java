package pe.gestion.notificaciones.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Canales del resumen diario elegidos por un usuario. */
@Entity
@Table(name = "preferencia_notificacion")
public class PreferenciaNotificacion {

    @Id
    private UUID usuarioId;
    private boolean correoActivo;
    private boolean whatsappActivo;
    private String telefono;
    private OffsetDateTime consentimientoEn;
    private OffsetDateTime actualizadoEn = OffsetDateTime.now();

    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public boolean isCorreoActivo() { return correoActivo; }
    public void setCorreoActivo(boolean correoActivo) { this.correoActivo = correoActivo; }
    public boolean isWhatsappActivo() { return whatsappActivo; }
    public void setWhatsappActivo(boolean whatsappActivo) { this.whatsappActivo = whatsappActivo; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public OffsetDateTime getConsentimientoEn() { return consentimientoEn; }
    public void setConsentimientoEn(OffsetDateTime consentimientoEn) { this.consentimientoEn = consentimientoEn; }
    public OffsetDateTime getActualizadoEn() { return actualizadoEn; }
    public void setActualizadoEn(OffsetDateTime actualizadoEn) { this.actualizadoEn = actualizadoEn; }
}
