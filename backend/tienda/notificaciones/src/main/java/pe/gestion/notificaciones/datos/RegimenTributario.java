package pe.gestion.notificaciones.datos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Régimen tributario de la empresa desde un período (historial). */
@Entity
@Table(name = "regimen_tributario")
public class RegimenTributario {

    @Id
    private UUID id = UUID.randomUUID();
    private LocalDate desde;
    private String regimen;
    private String nota;
    private String estado = "VIGENTE";
    private UUID usuarioId;
    private OffsetDateTime registradoEn = OffsetDateTime.now();

    public UUID getId() { return id; }
    public LocalDate getDesde() { return desde; }
    public void setDesde(LocalDate desde) { this.desde = desde; }
    public String getRegimen() { return regimen; }
    public void setRegimen(String regimen) { this.regimen = regimen; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
    public void setRegistradoEn(OffsetDateTime registradoEn) { this.registradoEn = registradoEn; }
}
