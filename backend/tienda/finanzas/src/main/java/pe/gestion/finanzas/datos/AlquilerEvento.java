package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Historial del contrato: ajustes de renta, condonaciones de mora, finalización y anulación. */
@Entity
@Table(name = "alquiler_evento")
public class AlquilerEvento {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID contratoId;
    private String tipo;
    private UUID cuotaId;
    private BigDecimal monto;
    private String detalle;
    private UUID usuarioId;
    private OffsetDateTime registradoEn = OffsetDateTime.now();

    public AlquilerEvento() {}

    public UUID getId() { return id; }
    public UUID getContratoId() { return contratoId; }
    public void setContratoId(UUID contratoId) { this.contratoId = contratoId; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public UUID getCuotaId() { return cuotaId; }
    public void setCuotaId(UUID cuotaId) { this.cuotaId = cuotaId; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public String getDetalle() { return detalle; }
    public void setDetalle(String detalle) { this.detalle = detalle; }
    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
    public void setRegistradoEn(OffsetDateTime registradoEn) { this.registradoEn = registradoEn; }
}
