package pe.gestion.notificaciones.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Vencimiento de una fuente reunido en la bandeja de avisos. */
@Entity
@Table(name = "aviso")
public class Aviso {

    @Id
    private UUID id = UUID.randomUUID();
    private String fuente;
    private UUID referenciaId;
    private String huella;
    private String titulo;
    private String contraparte;
    private BigDecimal monto;
    private LocalDate vencimiento;
    private String estado = "ACTIVO";
    private OffsetDateTime creadoEn = OffsetDateTime.now();
    private OffsetDateTime resueltoEn;
    private UUID sedeId;
    private UUID responsableId;

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public UUID getResponsableId() { return responsableId; }
    public void setResponsableId(UUID responsableId) { this.responsableId = responsableId; }
    public String getFuente() { return fuente; }
    public void setFuente(String fuente) { this.fuente = fuente; }
    public UUID getReferenciaId() { return referenciaId; }
    public void setReferenciaId(UUID referenciaId) { this.referenciaId = referenciaId; }
    public String getHuella() { return huella; }
    public void setHuella(String huella) { this.huella = huella; }
    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }
    public String getContraparte() { return contraparte; }
    public void setContraparte(String contraparte) { this.contraparte = contraparte; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public LocalDate getVencimiento() { return vencimiento; }
    public void setVencimiento(LocalDate vencimiento) { this.vencimiento = vencimiento; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
    public void setCreadoEn(OffsetDateTime creadoEn) { this.creadoEn = creadoEn; }
    public OffsetDateTime getResueltoEn() { return resueltoEn; }
    public void setResueltoEn(OffsetDateTime resueltoEn) { this.resueltoEn = resueltoEn; }
}
