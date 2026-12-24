package pe.gestion.ventas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Sobrante de un cierre de caja clasificado como venta que no se registró ("sin guía"). */
@Entity
@Table(name = "venta_sin_registro")
public class VentaSinRegistro extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private LocalDate fecha;
    private String medioPago;
    private BigDecimal monto;
    private UUID sesionId;

    protected VentaSinRegistro() {}

    public VentaSinRegistro(UUID sedeId, LocalDate fecha, String medioPago, BigDecimal monto, UUID sesionId) {
        this.sedeId = sedeId;
        this.fecha = fecha;
        this.medioPago = medioPago;
        this.monto = monto;
        this.sesionId = sesionId;
    }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public LocalDate getFecha() { return fecha; }
    public String getMedioPago() { return medioPago; }
    public BigDecimal getMonto() { return monto; }
    public UUID getSesionId() { return sesionId; }
}
