package pe.gestion.personal.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Marca de asistencia de un empleado en un día; queda cerrada cuando un periodo de pago la incluye. */
@Entity
@Table(name = "asistencia")
public class Asistencia extends EntidadAuditada {

    public static final String COMPLETO = "COMPLETO";
    public static final String MEDIO_DIA = "MEDIO_DIA";
    public static final String DESCANSO = "DESCANSO";
    public static final String FALTA_JUSTIFICADA = "FALTA_JUSTIFICADA";
    public static final String FALTA_INJUSTIFICADA = "FALTA_INJUSTIFICADA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID empleadoId;
    private LocalDate fecha;
    private String marca;
    private LocalTime horaSalida;
    private String decision;
    private BigDecimal horasExtra = BigDecimal.ZERO;
    private String observacion;
    private UUID periodoId;

    protected Asistencia() {}

    public Asistencia(UUID empleadoId, LocalDate fecha) {
        this.empleadoId = empleadoId;
        this.fecha = fecha;
    }

    public void marcar(String marca, LocalTime horaSalida, String decision, BigDecimal horasExtra, String observacion) {
        this.marca = marca;
        this.horaSalida = horaSalida;
        this.decision = decision;
        this.horasExtra = horasExtra == null ? BigDecimal.ZERO : horasExtra;
        this.observacion = observacion;
    }

    public boolean falta() {
        return FALTA_JUSTIFICADA.equals(marca) || FALTA_INJUSTIFICADA.equals(marca);
    }

    public UUID getId() { return id; }
    public UUID getEmpleadoId() { return empleadoId; }
    public LocalDate getFecha() { return fecha; }
    public String getMarca() { return marca; }
    public LocalTime getHoraSalida() { return horaSalida; }
    public String getDecision() { return decision; }
    public BigDecimal getHorasExtra() { return horasExtra; }
    public String getObservacion() { return observacion; }
    public UUID getPeriodoId() { return periodoId; }
    public void setPeriodoId(UUID periodoId) { this.periodoId = periodoId; }
}
