package pe.gestion.personal.datos;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "horario")
public class Horario extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID empleadoId;
    private UUID turnoId;
    private LocalDate fecha;
    private LocalDateTime inicio;
    private LocalDateTime fin;

    protected Horario() {}

    public Horario(UUID empleadoId, UUID turnoId, LocalDate fecha, LocalDateTime inicio, LocalDateTime fin) {
        this.empleadoId = empleadoId;
        this.turnoId = turnoId;
        this.fecha = fecha;
        this.inicio = inicio;
        this.fin = fin;
    }

    public UUID getId() { return id; }
    public UUID getEmpleadoId() { return empleadoId; }
    public UUID getTurnoId() { return turnoId; }
    public LocalDate getFecha() { return fecha; }
    public LocalDateTime getInicio() { return inicio; }
    public LocalDateTime getFin() { return fin; }
}
