package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Cuota mensual de un contrato: renta, mora (calculada hasta fijarse) y lo pagado por concepto; los cargos van aparte. */
@Entity
@Table(name = "alquiler_cuota")
public class AlquilerCuota {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID contratoId;
    private LocalDate mes;
    private LocalDate vencimiento;
    private BigDecimal renta;
    private BigDecimal mora = BigDecimal.ZERO;
    private BigDecimal moraCondonada = BigDecimal.ZERO;
    private boolean moraFijada;
    private BigDecimal pagadoRenta = BigDecimal.ZERO;
    private BigDecimal pagadoMora = BigDecimal.ZERO;
    /** Renta antes de cobrar el último mes por días; nula si no se ajustó. */
    private BigDecimal rentaCompleta;
    /** Renta pagada de más al cobrar el último mes por días, que se usó o se devolvió al finalizar. */
    private BigDecimal rentaDevuelta = BigDecimal.ZERO;

    public AlquilerCuota() {}

    public UUID getId() { return id; }
    public UUID getContratoId() { return contratoId; }
    public void setContratoId(UUID contratoId) { this.contratoId = contratoId; }
    public LocalDate getMes() { return mes; }
    public void setMes(LocalDate mes) { this.mes = mes; }
    public LocalDate getVencimiento() { return vencimiento; }
    public void setVencimiento(LocalDate vencimiento) { this.vencimiento = vencimiento; }
    public BigDecimal getRenta() { return renta; }
    public void setRenta(BigDecimal renta) { this.renta = renta; }
    public BigDecimal getMora() { return mora; }
    public void setMora(BigDecimal mora) { this.mora = mora; }
    public BigDecimal getMoraCondonada() { return moraCondonada; }
    public void setMoraCondonada(BigDecimal moraCondonada) { this.moraCondonada = moraCondonada; }
    public boolean isMoraFijada() { return moraFijada; }
    public void setMoraFijada(boolean moraFijada) { this.moraFijada = moraFijada; }
    public BigDecimal getPagadoRenta() { return pagadoRenta; }
    public void setPagadoRenta(BigDecimal pagadoRenta) { this.pagadoRenta = pagadoRenta; }
    public BigDecimal getPagadoMora() { return pagadoMora; }
    public void setPagadoMora(BigDecimal pagadoMora) { this.pagadoMora = pagadoMora; }
    public BigDecimal getRentaCompleta() { return rentaCompleta; }
    public void setRentaCompleta(BigDecimal rentaCompleta) { this.rentaCompleta = rentaCompleta; }
    public BigDecimal getRentaDevuelta() { return rentaDevuelta; }
    public void setRentaDevuelta(BigDecimal rentaDevuelta) { this.rentaDevuelta = rentaDevuelta; }
}
