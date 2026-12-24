package pe.gestion.personal.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Periodo de pago de un empleado (regular o liquidación) con su cálculo y estado. */
@Entity
@Table(name = "periodo_pago")
public class PeriodoPago extends EntidadAuditada {

    public static final String REGULAR = "REGULAR";
    public static final String LIQUIDACION = "LIQUIDACION";
    public static final String BORRADOR = "BORRADOR";
    public static final String CONFIRMADO = "CONFIRMADO";
    public static final String PAGADO = "PAGADO";
    public static final String ANULADO = "ANULADO";

    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID empleadoId;
    private UUID sedeId;
    private String tipo;
    private String frecuencia;
    private String modalidad;
    private LocalDate desde;
    private LocalDate hasta;
    private String estado = BORRADOR;
    private int diasCompletos;
    private int mediosDias;
    private int descansos;
    private int faltas;
    private int sinMarcar;
    private BigDecimal horasExtra = CERO;
    private BigDecimal base = CERO;
    private BigDecimal descuentoFaltas = CERO;
    private BigDecimal descuentoMedios = CERO;
    private BigDecimal importeHorasExtra = CERO;
    private BigDecimal bonos = CERO;
    private BigDecimal otrosDescuentos = CERO;
    @Column(name = "pagos_a_cuenta")
    private BigDecimal pagosACuenta = CERO;
    private BigDecimal cargosPendientes = CERO;
    private BigDecimal descuentoCargos = CERO;
    private boolean descuentoCargosFijado;
    private BigDecimal neto = CERO;
    private Boolean condonarNoCubierto;
    private String motivoCondonacion;
    private String motivoAnulacion;
    private UUID confirmadoPor;
    private OffsetDateTime confirmadoEn;

    protected PeriodoPago() {}

    public PeriodoPago(UUID empleadoId, UUID sedeId, String tipo, String frecuencia, String modalidad, LocalDate desde,
                       LocalDate hasta) {
        this.empleadoId = empleadoId;
        this.sedeId = sedeId;
        this.tipo = tipo;
        this.frecuencia = frecuencia;
        this.modalidad = modalidad;
        this.desde = desde;
        this.hasta = hasta;
    }

    public boolean borrador() { return BORRADOR.equals(estado); }
    public boolean liquidacion() { return LIQUIDACION.equals(tipo); }

    /** Ingresos del periodo: base, horas extra y bonos. */
    public BigDecimal ingresos() {
        return base.add(importeHorasExtra).add(bonos);
    }

    /** Descuentos distintos de los cargos. */
    public BigDecimal descuentosSinCargos() {
        return descuentoFaltas.add(descuentoMedios).add(pagosACuenta).add(otrosDescuentos);
    }

    public void contar(int completos, int medios, int descansos, int faltas, int sinMarcar, BigDecimal horasExtra) {
        this.diasCompletos = completos;
        this.mediosDias = medios;
        this.descansos = descansos;
        this.faltas = faltas;
        this.sinMarcar = sinMarcar;
        this.horasExtra = horasExtra;
    }

    public void importes(String modalidad, BigDecimal base, BigDecimal descuentoFaltas, BigDecimal descuentoMedios,
                         BigDecimal importeHorasExtra) {
        this.modalidad = modalidad;
        this.base = base;
        this.descuentoFaltas = descuentoFaltas;
        this.descuentoMedios = descuentoMedios;
        this.importeHorasExtra = importeHorasExtra;
    }

    public void confirmar(UUID usuario) {
        this.estado = CONFIRMADO;
        this.confirmadoPor = usuario;
        this.confirmadoEn = OffsetDateTime.now();
    }

    public void anular(String motivo) {
        this.estado = ANULADO;
        this.motivoAnulacion = motivo;
    }

    public UUID getId() { return id; }
    public UUID getEmpleadoId() { return empleadoId; }
    public UUID getSedeId() { return sedeId; }
    public String getTipo() { return tipo; }
    public String getFrecuencia() { return frecuencia; }
    public String getModalidad() { return modalidad; }
    public LocalDate getDesde() { return desde; }
    public LocalDate getHasta() { return hasta; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public int getDiasCompletos() { return diasCompletos; }
    public int getMediosDias() { return mediosDias; }
    public int getDescansos() { return descansos; }
    public int getFaltas() { return faltas; }
    public int getSinMarcar() { return sinMarcar; }
    public BigDecimal getHorasExtra() { return horasExtra; }
    public BigDecimal getBase() { return base; }
    public BigDecimal getDescuentoFaltas() { return descuentoFaltas; }
    public BigDecimal getDescuentoMedios() { return descuentoMedios; }
    public BigDecimal getImporteHorasExtra() { return importeHorasExtra; }
    public BigDecimal getBonos() { return bonos; }
    public void setBonos(BigDecimal bonos) { this.bonos = bonos; }
    public BigDecimal getOtrosDescuentos() { return otrosDescuentos; }
    public void setOtrosDescuentos(BigDecimal otrosDescuentos) { this.otrosDescuentos = otrosDescuentos; }
    public BigDecimal getPagosACuenta() { return pagosACuenta; }
    public void setPagosACuenta(BigDecimal pagosACuenta) { this.pagosACuenta = pagosACuenta; }
    public BigDecimal getCargosPendientes() { return cargosPendientes; }
    public void setCargosPendientes(BigDecimal cargosPendientes) { this.cargosPendientes = cargosPendientes; }
    public BigDecimal getDescuentoCargos() { return descuentoCargos; }
    public void setDescuentoCargos(BigDecimal descuentoCargos) { this.descuentoCargos = descuentoCargos; }
    public boolean isDescuentoCargosFijado() { return descuentoCargosFijado; }
    public void setDescuentoCargosFijado(boolean fijado) { this.descuentoCargosFijado = fijado; }
    public BigDecimal getNeto() { return neto; }
    public void setNeto(BigDecimal neto) { this.neto = neto; }
    public Boolean getCondonarNoCubierto() { return condonarNoCubierto; }
    public String getMotivoCondonacion() { return motivoCondonacion; }
    public void condonacion(Boolean condonar, String motivo) {
        this.condonarNoCubierto = condonar;
        this.motivoCondonacion = motivo;
    }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public UUID getConfirmadoPor() { return confirmadoPor; }
    public OffsetDateTime getConfirmadoEn() { return confirmadoEn; }
}
