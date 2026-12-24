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

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Cobro (contrato COBRADO) o pago (PAGADO) de cuotas de alquiler con el origen del dinero. */
@Entity
@Table(name = "alquiler_pago")
public class AlquilerPago extends EntidadAuditada {
    public static final String VIGENTE = "VIGENTE";
    public static final String ANULADO = "ANULADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID contratoId;
    private LocalDate fecha;
    private BigDecimal monto;
    private String origen;
    private UUID sedeId;
    private UUID cajaId;
    private UUID apartadoId;
    private UUID cuentaId;
    private String medio;
    private String referencia;
    private boolean conGarantia;
    private String estado = VIGENTE;
    private String motivoAnulacion;
    private UUID anuladoPor;
    private OffsetDateTime anuladoEn;
    private String idempotencia;

    public AlquilerPago() {}

    public boolean vigente() { return VIGENTE.equals(estado); }

    public void anular(String motivo, UUID usuario) {
        estado = ANULADO;
        motivoAnulacion = motivo;
        anuladoPor = usuario;
        anuladoEn = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getContratoId() { return contratoId; }
    public void setContratoId(UUID contratoId) { this.contratoId = contratoId; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public String getOrigen() { return origen; }
    public void setOrigen(String origen) { this.origen = origen; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public UUID getCajaId() { return cajaId; }
    public void setCajaId(UUID cajaId) { this.cajaId = cajaId; }
    public UUID getApartadoId() { return apartadoId; }
    public void setApartadoId(UUID apartadoId) { this.apartadoId = apartadoId; }
    public UUID getCuentaId() { return cuentaId; }
    public void setCuentaId(UUID cuentaId) { this.cuentaId = cuentaId; }
    public String getMedio() { return medio; }
    public void setMedio(String medio) { this.medio = medio; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }
    public boolean isConGarantia() { return conGarantia; }
    public void setConGarantia(boolean conGarantia) { this.conGarantia = conGarantia; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public void setMotivoAnulacion(String motivoAnulacion) { this.motivoAnulacion = motivoAnulacion; }
    public UUID getAnuladoPor() { return anuladoPor; }
    public void setAnuladoPor(UUID anuladoPor) { this.anuladoPor = anuladoPor; }
    public OffsetDateTime getAnuladoEn() { return anuladoEn; }
    public void setAnuladoEn(OffsetDateTime anuladoEn) { this.anuladoEn = anuladoEn; }
    public String getIdempotencia() { return idempotencia; }
    public void setIdempotencia(String idempotencia) { this.idempotencia = idempotencia; }
}
