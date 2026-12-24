package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Cargo de una cuota: servicios repartidos o un concepto agregado a mano. */
@Entity
@Table(name = "alquiler_cargo")
public class AlquilerCargo {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID contratoId;
    private UUID cuotaId;
    private String concepto;
    private String categoria;
    private BigDecimal monto;
    private BigDecimal pagado = BigDecimal.ZERO;
    private UUID servicioId;
    private UUID obligacionId;
    private UUID usuarioId;
    private OffsetDateTime registradoEn = OffsetDateTime.now();

    public AlquilerCargo() {}

    public UUID getId() { return id; }
    public UUID getContratoId() { return contratoId; }
    public void setContratoId(UUID contratoId) { this.contratoId = contratoId; }
    public UUID getCuotaId() { return cuotaId; }
    public void setCuotaId(UUID cuotaId) { this.cuotaId = cuotaId; }
    public String getConcepto() { return concepto; }
    public void setConcepto(String concepto) { this.concepto = concepto; }
    public String getCategoria() { return categoria; }
    public void setCategoria(String categoria) { this.categoria = categoria; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public BigDecimal getPagado() { return pagado; }
    public void setPagado(BigDecimal pagado) { this.pagado = pagado; }
    public UUID getServicioId() { return servicioId; }
    public void setServicioId(UUID servicioId) { this.servicioId = servicioId; }
    public UUID getObligacionId() { return obligacionId; }
    public void setObligacionId(UUID obligacionId) { this.obligacionId = obligacionId; }
    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
    public void setRegistradoEn(OffsetDateTime registradoEn) { this.registradoEn = registradoEn; }
}
