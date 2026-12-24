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

/** Consumo del personal anotado en modo reporte diario: suma al reporte del día y crea un cargo al empleado. */
@Entity
@Table(name = "consumo_personal")
public class ConsumoPersonal extends EntidadAuditada {

    public static final String VIGENTE = "VIGENTE";
    public static final String ANULADO = "ANULADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private LocalDate fecha;
    private UUID empleadoId;
    private BigDecimal monto;
    private String descripcion;
    private UUID cargoId;
    private String estado = VIGENTE;
    private String motivoAnulacion;

    protected ConsumoPersonal() {}

    public ConsumoPersonal(UUID sedeId, LocalDate fecha, UUID empleadoId, BigDecimal monto, String descripcion) {
        this.sedeId = sedeId;
        this.fecha = fecha;
        this.empleadoId = empleadoId;
        this.monto = monto;
        this.descripcion = descripcion;
    }

    public void anular(String motivo) {
        this.estado = ANULADO;
        this.motivoAnulacion = motivo;
    }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public LocalDate getFecha() { return fecha; }
    public UUID getEmpleadoId() { return empleadoId; }
    public BigDecimal getMonto() { return monto; }
    public String getDescripcion() { return descripcion; }
    public UUID getCargoId() { return cargoId; }
    public void setCargoId(UUID cargoId) { this.cargoId = cargoId; }
    public String getEstado() { return estado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
}
