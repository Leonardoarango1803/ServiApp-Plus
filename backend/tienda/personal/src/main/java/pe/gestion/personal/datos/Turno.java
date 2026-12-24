package pe.gestion.personal.datos;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "turno")
public class Turno extends EntidadAuditada {

    public static final String COMPLETA = "COMPLETA";
    public static final String MEDIA = "MEDIA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String nombre;
    private LocalTime horaInicio;
    private LocalTime horaFin;
    private int descansoMinutos;
    private boolean activo = true;
    private String jornada = COMPLETA;

    protected Turno() {}

    public Turno(String nombre, LocalTime horaInicio, LocalTime horaFin, int descansoMinutos) {
        this.nombre = nombre;
        this.horaInicio = horaInicio;
        this.horaFin = horaFin;
        this.descansoMinutos = descansoMinutos;
    }

    /** Tramo total (incluye descanso); cruza la medianoche si la hora de fin no es posterior a la de inicio. */
    public Duration tramo() {
        Duration d = Duration.between(horaInicio, horaFin);
        return d.isNegative() || d.isZero() ? d.plusDays(1) : d;
    }

    /** Horas trabajadas: tramo menos descanso. */
    public Duration duracion() {
        return tramo().minusMinutes(descansoMinutos);
    }

    public LocalDateTime inicioEn(LocalDate fecha) {
        return fecha.atTime(horaInicio);
    }

    public LocalDateTime finEn(LocalDate fecha) {
        return inicioEn(fecha).plus(tramo());
    }

    public UUID getId() { return id; }
    public String getNombre() { return nombre; }
    public LocalTime getHoraInicio() { return horaInicio; }
    public LocalTime getHoraFin() { return horaFin; }
    public int getDescansoMinutos() { return descansoMinutos; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public String getJornada() { return jornada; }
    public void setJornada(String jornada) { this.jornada = jornada; }
}
