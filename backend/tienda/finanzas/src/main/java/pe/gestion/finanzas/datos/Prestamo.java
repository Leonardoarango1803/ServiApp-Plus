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

/** Préstamo recibido u otorgado, con la modalidad en que se pactó y el destino de su desembolso. */
@Entity
@Table(name = "prestamo")
public class Prestamo extends EntidadAuditada {
    public static final String RECIBIDO = "RECIBIDO";
    public static final String OTORGADO = "OTORGADO";
    public static final String INTERES_MENSUAL = "INTERES_MENSUAL";
    public static final String MONTO_FIJO = "MONTO_FIJO";
    public static final String CRONOGRAMA = "CRONOGRAMA";
    public static final String CUOTA_FIJA = "CUOTA_FIJA";
    public static final String VIGENTE = "VIGENTE";
    public static final String CANCELADO = "CANCELADO";
    public static final String ANULADO = "ANULADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String numero;
    private String direccion;
    private String contraparte;
    private String documento;
    private String telefono;
    private UUID sedeId;
    private LocalDate fechaDesembolso;
    private BigDecimal capital;
    private BigDecimal capitalPendiente;
    private String modalidad;
    private BigDecimal totalDevolver;
    private String frecuencia;
    private boolean saltaDomingos;
    private String tasaTipo;
    private BigDecimal tasa;
    private BigDecimal cargosCuota;
    private Integer numeroCuotas;
    private LocalDate primerVencimiento;
    private String destino;
    private UUID cajaId;
    private UUID sesionId;
    private UUID apartadoId;
    private UUID cuentaId;
    private UUID movimientoId;
    private String medio;
    private String referencia;
    private String estado = VIGENTE;
    private String nota;
    private String motivoAnulacion;
    private UUID anuladoPor;
    private OffsetDateTime anuladoEn;
    private String idempotencia;

    public Prestamo() {}

    public boolean recibido() { return RECIBIDO.equals(direccion); }

    public boolean interesMensual() { return INTERES_MENSUAL.equals(modalidad); }

    public boolean vigente() { return VIGENTE.equals(estado); }

    public void anular(String motivo, UUID usuario) {
        estado = ANULADO;
        motivoAnulacion = motivo;
        anuladoPor = usuario;
        anuladoEn = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public String getDireccion() { return direccion; }
    public void setDireccion(String direccion) { this.direccion = direccion; }
    public String getContraparte() { return contraparte; }
    public void setContraparte(String contraparte) { this.contraparte = contraparte; }
    public String getDocumento() { return documento; }
    public void setDocumento(String documento) { this.documento = documento; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public LocalDate getFechaDesembolso() { return fechaDesembolso; }
    public void setFechaDesembolso(LocalDate fechaDesembolso) { this.fechaDesembolso = fechaDesembolso; }
    public BigDecimal getCapital() { return capital; }
    public void setCapital(BigDecimal capital) { this.capital = capital; }
    public BigDecimal getCapitalPendiente() { return capitalPendiente; }
    public void setCapitalPendiente(BigDecimal capitalPendiente) { this.capitalPendiente = capitalPendiente; }
    public String getModalidad() { return modalidad; }
    public void setModalidad(String modalidad) { this.modalidad = modalidad; }
    public BigDecimal getTotalDevolver() { return totalDevolver; }
    public void setTotalDevolver(BigDecimal totalDevolver) { this.totalDevolver = totalDevolver; }
    public String getFrecuencia() { return frecuencia; }
    public void setFrecuencia(String frecuencia) { this.frecuencia = frecuencia; }
    public boolean isSaltaDomingos() { return saltaDomingos; }
    public void setSaltaDomingos(boolean saltaDomingos) { this.saltaDomingos = saltaDomingos; }
    public String getTasaTipo() { return tasaTipo; }
    public void setTasaTipo(String tasaTipo) { this.tasaTipo = tasaTipo; }
    public BigDecimal getTasa() { return tasa; }
    public void setTasa(BigDecimal tasa) { this.tasa = tasa; }
    public BigDecimal getCargosCuota() { return cargosCuota; }
    public void setCargosCuota(BigDecimal cargosCuota) { this.cargosCuota = cargosCuota; }
    public Integer getNumeroCuotas() { return numeroCuotas; }
    public void setNumeroCuotas(Integer numeroCuotas) { this.numeroCuotas = numeroCuotas; }
    public LocalDate getPrimerVencimiento() { return primerVencimiento; }
    public void setPrimerVencimiento(LocalDate primerVencimiento) { this.primerVencimiento = primerVencimiento; }
    public String getDestino() { return destino; }
    public void setDestino(String destino) { this.destino = destino; }
    public UUID getCajaId() { return cajaId; }
    public void setCajaId(UUID cajaId) { this.cajaId = cajaId; }
    public UUID getSesionId() { return sesionId; }
    public void setSesionId(UUID sesionId) { this.sesionId = sesionId; }
    public UUID getApartadoId() { return apartadoId; }
    public void setApartadoId(UUID apartadoId) { this.apartadoId = apartadoId; }
    public UUID getCuentaId() { return cuentaId; }
    public void setCuentaId(UUID cuentaId) { this.cuentaId = cuentaId; }
    public UUID getMovimientoId() { return movimientoId; }
    public void setMovimientoId(UUID movimientoId) { this.movimientoId = movimientoId; }
    public String getMedio() { return medio; }
    public void setMedio(String medio) { this.medio = medio; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public UUID getAnuladoPor() { return anuladoPor; }
    public OffsetDateTime getAnuladoEn() { return anuladoEn; }
    public String getIdempotencia() { return idempotencia; }
    public void setIdempotencia(String idempotencia) { this.idempotencia = idempotencia; }
}
