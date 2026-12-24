package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Renta vigente de un contrato desde un mes: la primera es la del contrato y las siguientes, ajustes. */
@Entity
@Table(name = "alquiler_renta")
public class AlquilerRenta {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID contratoId;
    private LocalDate desde;
    private BigDecimal renta;
    private String nota;
    private UUID usuarioId;
    private OffsetDateTime registradoEn = OffsetDateTime.now();

    public AlquilerRenta() {}

    public UUID getId() { return id; }
    public UUID getContratoId() { return contratoId; }
    public void setContratoId(UUID contratoId) { this.contratoId = contratoId; }
    public LocalDate getDesde() { return desde; }
    public void setDesde(LocalDate desde) { this.desde = desde; }
    public BigDecimal getRenta() { return renta; }
    public void setRenta(BigDecimal renta) { this.renta = renta; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
    public void setRegistradoEn(OffsetDateTime registradoEn) { this.registradoEn = registradoEn; }
}
