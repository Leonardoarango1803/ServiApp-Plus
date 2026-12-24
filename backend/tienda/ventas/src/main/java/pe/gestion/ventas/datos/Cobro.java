package pe.gestion.ventas.datos;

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

/** Cobro a un cliente, aplicado a uno o varios documentos por cobrar. */
@Entity
@Table(name = "cobro")
public class Cobro extends EntidadAuditada {

    public static final String VIGENTE = "VIGENTE";
    public static final String ANULADO = "ANULADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID clienteId;
    private UUID sedeId;
    private LocalDate fecha;
    private String medioPago;
    private BigDecimal monto;
    private String nota;
    private String estado = VIGENTE;
    private String motivoAnulacion;
    private UUID anuladoPor;
    private OffsetDateTime anuladoEn;
    private String idempotencia;

    protected Cobro() {}

    public Cobro(UUID clienteId, UUID sedeId, LocalDate fecha, String medioPago, BigDecimal monto, String nota,
                 String idempotencia) {
        this.clienteId = clienteId;
        this.sedeId = sedeId;
        this.fecha = fecha;
        this.medioPago = medioPago;
        this.monto = monto;
        this.nota = nota;
        this.idempotencia = idempotencia;
    }

    public void anular(String motivo, UUID usuario) {
        this.estado = ANULADO;
        this.motivoAnulacion = motivo;
        this.anuladoPor = usuario;
        this.anuladoEn = OffsetDateTime.now();
    }

    public boolean vigente() { return VIGENTE.equals(estado); }
    public UUID getId() { return id; }
    public UUID getClienteId() { return clienteId; }
    public UUID getSedeId() { return sedeId; }
    public LocalDate getFecha() { return fecha; }
    public String getMedioPago() { return medioPago; }
    public BigDecimal getMonto() { return monto; }
    public String getNota() { return nota; }
    public String getEstado() { return estado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public UUID getAnuladoPor() { return anuladoPor; }
    public OffsetDateTime getAnuladoEn() { return anuladoEn; }
}
