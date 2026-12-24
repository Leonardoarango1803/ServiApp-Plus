package pe.gestion.compras.datos;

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

/** Abono a un proveedor aplicado a uno o varios documentos por pagar. */
@Entity
@Table(name = "abono_proveedor")
public class AbonoProveedor extends EntidadAuditada {
    public static final String VIGENTE = "VIGENTE";
    public static final String ANULADO = "ANULADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private UUID proveedorId;
    private LocalDate fecha;
    private BigDecimal monto;
    private String origen;
    private String medio;
    private String referencia;
    private UUID apartadoId;
    private UUID sesionId;
    private UUID movimientoId;
    private UUID cuentaId;
    private String nota;
    private String estado = VIGENTE;
    private String motivoAnulacion;
    private UUID anuladoPor;
    private OffsetDateTime anuladoEn;
    private String idempotencia;

    public AbonoProveedor() {}

    public boolean vigente() { return VIGENTE.equals(estado); }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public UUID getProveedorId() { return proveedorId; }
    public void setProveedorId(UUID proveedorId) { this.proveedorId = proveedorId; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public String getOrigen() { return origen; }
    public void setOrigen(String origen) { this.origen = origen; }
    public String getMedio() { return medio; }
    public void setMedio(String medio) { this.medio = medio; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }
    public UUID getApartadoId() { return apartadoId; }
    public void setApartadoId(UUID apartadoId) { this.apartadoId = apartadoId; }
    public UUID getSesionId() { return sesionId; }
    public void setSesionId(UUID sesionId) { this.sesionId = sesionId; }
    public UUID getMovimientoId() { return movimientoId; }
    public UUID getCuentaId() { return cuentaId; }
    public void setCuentaId(UUID cuentaId) { this.cuentaId = cuentaId; }
    public void setMovimientoId(UUID movimientoId) { this.movimientoId = movimientoId; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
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
