package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Cuota de un préstamo con cronograma, o período de interés de uno INTERES_MENSUAL (capital 0, con inicio). Lo
 * pagado y lo condonado se llevan por concepto; el estado se deriva.
 */
@Entity
@Table(name = "prestamo_cuota")
public class PrestamoCuota {
    public static final String PENDIENTE = "PENDIENTE";
    public static final String PARCIAL = "PARCIAL";
    public static final String PAGADA = "PAGADA";
    public static final String VENCIDA = "VENCIDA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID prestamoId;
    private int numero;
    private LocalDate inicio;
    private LocalDate vencimiento;
    private BigDecimal capital = BigDecimal.ZERO;
    private BigDecimal interes = BigDecimal.ZERO;
    private BigDecimal cargos = BigDecimal.ZERO;
    private BigDecimal pagadoCapital = BigDecimal.ZERO;
    private BigDecimal pagadoInteres = BigDecimal.ZERO;
    private BigDecimal pagadoCargos = BigDecimal.ZERO;
    private BigDecimal condonado = BigDecimal.ZERO;
    private boolean fijado;
    private boolean reemplazada;

    protected PrestamoCuota() {}

    public PrestamoCuota(UUID prestamoId, int numero, LocalDate inicio, LocalDate vencimiento, BigDecimal capital,
                         BigDecimal interes, BigDecimal cargos) {
        this.prestamoId = prestamoId;
        this.numero = numero;
        this.inicio = inicio;
        this.vencimiento = vencimiento;
        this.capital = capital;
        this.interes = interes;
        this.cargos = cargos;
    }

    public BigDecimal total() { return capital.add(interes).add(cargos); }

    public BigDecimal pendienteCapital() { return capital.subtract(pagadoCapital); }

    public BigDecimal pendienteInteres() { return interes.subtract(pagadoInteres).subtract(condonado); }

    public BigDecimal pendienteCargos() { return cargos.subtract(pagadoCargos); }

    public BigDecimal pendiente() { return pendienteCapital().add(pendienteInteres()).add(pendienteCargos()); }

    public BigDecimal pagado() { return pagadoCapital.add(pagadoInteres).add(pagadoCargos); }

    /** Sin pagos ni condonaciones: se puede reemplazar o recalcular. */
    public boolean intacta() { return pagado().signum() == 0 && condonado.signum() == 0; }

    public String estado(LocalDate hoy) {
        if (pendiente().signum() <= 0) return PAGADA;
        if (vencimiento.isBefore(hoy)) return VENCIDA;
        return pagado().signum() > 0 || condonado.signum() > 0 ? PARCIAL : PENDIENTE;
    }

    public void aplicar(BigDecimal cargos, BigDecimal interes, BigDecimal capital) {
        pagadoCargos = pagadoCargos.add(cargos);
        pagadoInteres = pagadoInteres.add(interes);
        pagadoCapital = pagadoCapital.add(capital);
    }

    public void condonar(BigDecimal monto) { condonado = condonado.add(monto); }

    public UUID getId() { return id; }
    public UUID getPrestamoId() { return prestamoId; }
    public int getNumero() { return numero; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getVencimiento() { return vencimiento; }
    public BigDecimal getCapital() { return capital; }
    public BigDecimal getInteres() { return interes; }
    public void setInteres(BigDecimal interes) { this.interes = interes; }
    public BigDecimal getCargos() { return cargos; }
    public BigDecimal getPagadoCapital() { return pagadoCapital; }
    public BigDecimal getPagadoInteres() { return pagadoInteres; }
    public BigDecimal getPagadoCargos() { return pagadoCargos; }
    public BigDecimal getCondonado() { return condonado; }
    public boolean isFijado() { return fijado; }
    public void setFijado(boolean fijado) { this.fijado = fijado; }
    public boolean isReemplazada() { return reemplazada; }
    public void setReemplazada(boolean reemplazada) { this.reemplazada = reemplazada; }
}
