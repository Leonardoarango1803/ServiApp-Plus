package pe.gestion.personal.datos;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Alerta de ausencia marcada como atendida; se identifica por el empleado y el inicio de la racha. */
@Entity
@Table(name = "alerta_atendida")
public class AlertaAtendida extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID empleadoId;
    private LocalDate desde;
    private String nota;

    protected AlertaAtendida() {}

    public AlertaAtendida(UUID empleadoId, LocalDate desde, String nota) {
        this.empleadoId = empleadoId;
        this.desde = desde;
        this.nota = nota;
    }

    public UUID getId() { return id; }
    public UUID getEmpleadoId() { return empleadoId; }
    public LocalDate getDesde() { return desde; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
}
