package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Obligación de un período de un gasto fijo, con su recibo, lo pagado y si se omitió. */
@Entity
@Table(name = "gasto_obligacion")
public class GastoObligacion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID gastoId;
    private LocalDate periodoInicio;
    private LocalDate periodoFin;
    private LocalDate vencimiento;
    private String categoria;
    private BigDecimal estimado;
    private BigDecimal monto = BigDecimal.ZERO;
    private BigDecimal pagado = BigDecimal.ZERO;
    private boolean recibo;
    private String reciboNumero;
    private LocalDate reciboEmision;
    private boolean omitida;
    private String motivoOmision;

    public GastoObligacion() {}

    public UUID getId() { return id; }
    public UUID getGastoId() { return gastoId; }
    public void setGastoId(UUID gastoId) { this.gastoId = gastoId; }
    public LocalDate getPeriodoInicio() { return periodoInicio; }
    public void setPeriodoInicio(LocalDate periodoInicio) { this.periodoInicio = periodoInicio; }
    public LocalDate getPeriodoFin() { return periodoFin; }
    public void setPeriodoFin(LocalDate periodoFin) { this.periodoFin = periodoFin; }
    public LocalDate getVencimiento() { return vencimiento; }
    public void setVencimiento(LocalDate vencimiento) { this.vencimiento = vencimiento; }
    public String getCategoria() { return categoria; }
    public void setCategoria(String categoria) { this.categoria = categoria; }
    public BigDecimal getEstimado() { return estimado; }
    public void setEstimado(BigDecimal estimado) { this.estimado = estimado; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public BigDecimal getPagado() { return pagado; }
    public void setPagado(BigDecimal pagado) { this.pagado = pagado; }
    public boolean isRecibo() { return recibo; }
    public void setRecibo(boolean recibo) { this.recibo = recibo; }
    public String getReciboNumero() { return reciboNumero; }
    public void setReciboNumero(String reciboNumero) { this.reciboNumero = reciboNumero; }
    public LocalDate getReciboEmision() { return reciboEmision; }
    public void setReciboEmision(LocalDate reciboEmision) { this.reciboEmision = reciboEmision; }
    public boolean isOmitida() { return omitida; }
    public void setOmitida(boolean omitida) { this.omitida = omitida; }
    public String getMotivoOmision() { return motivoOmision; }
    public void setMotivoOmision(String motivoOmision) { this.motivoOmision = motivoOmision; }
}
