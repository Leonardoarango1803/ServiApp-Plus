package pe.gestion.notificaciones.datos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Marca de una obligación tributaria presentada. */
@Entity
@Table(name = "declaracion")
public class Declaracion {

    @Id
    private UUID id = UUID.randomUUID();
    private String obligacion;
    private String periodo;
    private LocalDate presentadaEn;
    private String numeroOrden;
    private String nota;
    private String estado = "VIGENTE";
    private String motivo;
    private UUID usuarioId;
    private OffsetDateTime registradoEn = OffsetDateTime.now();
    private UUID deshechaPor;
    private OffsetDateTime deshechaEn;

    public UUID getId() { return id; }
    public String getObligacion() { return obligacion; }
    public void setObligacion(String obligacion) { this.obligacion = obligacion; }
    public String getPeriodo() { return periodo; }
    public void setPeriodo(String periodo) { this.periodo = periodo; }
    public LocalDate getPresentadaEn() { return presentadaEn; }
    public void setPresentadaEn(LocalDate presentadaEn) { this.presentadaEn = presentadaEn; }
    public String getNumeroOrden() { return numeroOrden; }
    public void setNumeroOrden(String numeroOrden) { this.numeroOrden = numeroOrden; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
    public void setRegistradoEn(OffsetDateTime registradoEn) { this.registradoEn = registradoEn; }
    public UUID getDeshechaPor() { return deshechaPor; }
    public void setDeshechaPor(UUID deshechaPor) { this.deshechaPor = deshechaPor; }
    public OffsetDateTime getDeshechaEn() { return deshechaEn; }
    public void setDeshechaEn(OffsetDateTime deshechaEn) { this.deshechaEn = deshechaEn; }
}
