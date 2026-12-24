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

/** Pago de un préstamo recibido o cobro de uno otorgado, con su desglose y el origen del dinero. */
@Entity
@Table(name = "prestamo_pago")
public class PrestamoPago extends EntidadAuditada {
    public static final String VIGENTE = "VIGENTE";
    public static final String ANULADO = "ANULADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID prestamoId;
    private LocalDate fecha;
    private BigDecimal monto;
    private BigDecimal cargos = BigDecimal.ZERO;
    private BigDecimal interes = BigDecimal.ZERO;
    private BigDecimal capital = BigDecimal.ZERO;
    private String eleccion;
    private String origen;
    private UUID sedeId;
    private UUID cajaId;
    private UUID apartadoId;
    private UUID cuentaId;
    private String medio;
    private String referencia;
    private UUID movInteresId;
    private UUID movCapitalId;
    private String estado = VIGENTE;
    private String motivoAnulacion;
    private UUID anuladoPor;
    private OffsetDateTime anuladoEn;
    private String idempotencia;

    public PrestamoPago() {}

    public boolean vigente() { return VIGENTE.equals(estado); }

    public void anular(String motivo, UUID usuario) {
        estado = ANULADO;
        motivoAnulacion = motivo;
        anuladoPor = usuario;
        anuladoEn = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getPrestamoId() { return prestamoId; }
    public void setPrestamoId(UUID prestamoId) { this.prestamoId = prestamoId; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public BigDecimal getCargos() { return cargos; }
    public void setCargos(BigDecimal cargos) { this.cargos = cargos; }
    public BigDecimal getInteres() { return interes; }
    public void setInteres(BigDecimal interes) { this.interes = interes; }
    public BigDecimal getCapital() { return capital; }
    public void setCapital(BigDecimal capital) { this.capital = capital; }
    public String getEleccion() { return eleccion; }
    public void setEleccion(String eleccion) { this.eleccion = eleccion; }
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
    public UUID getMovInteresId() { return movInteresId; }
    public void setMovInteresId(UUID movInteresId) { this.movInteresId = movInteresId; }
    public UUID getMovCapitalId() { return movCapitalId; }
    public void setMovCapitalId(UUID movCapitalId) { this.movCapitalId = movCapitalId; }
    public String getEstado() { return estado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public UUID getAnuladoPor() { return anuladoPor; }
    public OffsetDateTime getAnuladoEn() { return anuladoEn; }
    public String getIdempotencia() { return idempotencia; }
    public void setIdempotencia(String idempotencia) { this.idempotencia = idempotencia; }
}
