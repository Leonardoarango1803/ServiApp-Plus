package pe.gestion.compras.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Gasto de una recepción (flete, pasajes) pagado desde la caja o por un medio externo. */
@Entity
@Table(name = "recepcion_gasto")
public class RecepcionGasto extends EntidadAuditada {
    public static final String VIGENTE = "VIGENTE";
    public static final String ANULADO = "ANULADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID recepcionId;
    private String categoria;
    private BigDecimal monto;
    private String origen;
    private String medio;
    private String referencia;
    private UUID empleadoId;
    private String nota;
    private UUID sesionId;
    private UUID movimientoId;
    private String estado = VIGENTE;
    private String motivoAnulacion;
    private UUID anuladoPor;
    private OffsetDateTime anuladoEn;

    public RecepcionGasto() {}

    public boolean vigente() { return VIGENTE.equals(estado); }

    public UUID getId() { return id; }
    public UUID getRecepcionId() { return recepcionId; }
    public void setRecepcionId(UUID recepcionId) { this.recepcionId = recepcionId; }
    public String getCategoria() { return categoria; }
    public void setCategoria(String categoria) { this.categoria = categoria; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public String getOrigen() { return origen; }
    public void setOrigen(String origen) { this.origen = origen; }
    public String getMedio() { return medio; }
    public void setMedio(String medio) { this.medio = medio; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }
    public UUID getEmpleadoId() { return empleadoId; }
    public void setEmpleadoId(UUID empleadoId) { this.empleadoId = empleadoId; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
    public UUID getSesionId() { return sesionId; }
    public void setSesionId(UUID sesionId) { this.sesionId = sesionId; }
    public UUID getMovimientoId() { return movimientoId; }
    public void setMovimientoId(UUID movimientoId) { this.movimientoId = movimientoId; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public void setMotivoAnulacion(String motivoAnulacion) { this.motivoAnulacion = motivoAnulacion; }
    public UUID getAnuladoPor() { return anuladoPor; }
    public void setAnuladoPor(UUID anuladoPor) { this.anuladoPor = anuladoPor; }
    public OffsetDateTime getAnuladoEn() { return anuladoEn; }
    public void setAnuladoEn(OffsetDateTime anuladoEn) { this.anuladoEn = anuladoEn; }
}
