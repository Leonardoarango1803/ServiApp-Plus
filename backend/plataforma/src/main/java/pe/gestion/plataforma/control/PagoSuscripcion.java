package pe.gestion.plataforma.control;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Un pago de la suscripción registrado a mano por un operador. */
@Entity
@Table(name = "pago_suscripcion", schema = "plataforma")
public class PagoSuscripcion {

    @Id
    private UUID id;
    private UUID empresaId;
    private LocalDate fecha;
    private BigDecimal monto;
    private BigDecimal esperado;
    private String medio;
    private String referencia;
    private String observacion;
    private UUID planId;
    private String ciclo;
    private int periodos;
    private LocalDate desde;
    private LocalDate hasta;
    private UUID operadorId;
    private boolean anulado;
    private String motivoAnulacion;
    private UUID anuladoPor;
    private OffsetDateTime anuladoEn;
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    protected PagoSuscripcion() {}

    public PagoSuscripcion(UUID empresaId, LocalDate fecha, BigDecimal monto, BigDecimal esperado, String medio,
                           String referencia, String observacion, UUID planId, String ciclo, int periodos,
                           LocalDate desde, LocalDate hasta, UUID operadorId) {
        this.id = UUID.randomUUID();
        this.empresaId = empresaId;
        this.fecha = fecha;
        this.monto = monto;
        this.esperado = esperado;
        this.medio = medio;
        this.referencia = referencia;
        this.observacion = observacion;
        this.planId = planId;
        this.ciclo = ciclo;
        this.periodos = periodos;
        this.desde = desde;
        this.hasta = hasta;
        this.operadorId = operadorId;
    }

    public void anular(String motivo, UUID operador) {
        this.anulado = true;
        this.motivoAnulacion = motivo;
        this.anuladoPor = operador;
        this.anuladoEn = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public LocalDate getFecha() { return fecha; }
    public BigDecimal getMonto() { return monto; }
    public BigDecimal getEsperado() { return esperado; }
    public String getMedio() { return medio; }
    public String getReferencia() { return referencia; }
    public String getObservacion() { return observacion; }
    public UUID getPlanId() { return planId; }
    public String getCiclo() { return ciclo; }
    public int getPeriodos() { return periodos; }
    public LocalDate getDesde() { return desde; }
    public LocalDate getHasta() { return hasta; }
    public UUID getOperadorId() { return operadorId; }
    public boolean isAnulado() { return anulado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public UUID getAnuladoPor() { return anuladoPor; }
    public OffsetDateTime getAnuladoEn() { return anuladoEn; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
}
