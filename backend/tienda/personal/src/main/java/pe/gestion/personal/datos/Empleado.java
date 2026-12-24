package pe.gestion.personal.datos;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "empleado")
public class Empleado extends EntidadAuditada {

    public static final String ACTIVO = "ACTIVO";
    public static final String CESADO = "CESADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String tipoDocumento;
    private String numeroDocumento;
    private String nombres;
    private String apellidos;
    private String telefono;
    private LocalDate fechaIngreso;
    private UUID puestoId;
    private UUID sedeId;
    private String estado = ACTIVO;
    private LocalDate fechaCese;
    private String motivoCese;
    private UUID usuarioId;
    private String regimenLaboral = "SIN_PLANILLA";
    private String sistemaPension = "NINGUNO";
    private String afp;
    private String cuspp;
    private String tipoEmpleado = "PERMANENTE";
    private LocalDate finPrevisto;
    private String frecuenciaPago = "SEMANAL";
    private Integer diaPago;
    private LocalDate inicioPagos;

    protected Empleado() {}

    public Empleado(String tipoDocumento, String numeroDocumento) {
        this.tipoDocumento = tipoDocumento;
        this.numeroDocumento = numeroDocumento;
    }

    public void cesar(LocalDate fecha, String motivo) {
        this.estado = CESADO;
        this.fechaCese = fecha;
        this.motivoCese = motivo;
    }

    public boolean activo() {
        return ACTIVO.equals(estado);
    }

    public String nombreCompleto() {
        return nombres + " " + apellidos;
    }

    public UUID getId() { return id; }
    public String getTipoDocumento() { return tipoDocumento; }
    public String getNumeroDocumento() { return numeroDocumento; }
    public String getNombres() { return nombres; }
    public void setNombres(String nombres) { this.nombres = nombres; }
    public String getApellidos() { return apellidos; }
    public void setApellidos(String apellidos) { this.apellidos = apellidos; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public LocalDate getFechaIngreso() { return fechaIngreso; }
    public void setFechaIngreso(LocalDate fechaIngreso) { this.fechaIngreso = fechaIngreso; }
    public UUID getPuestoId() { return puestoId; }
    public void setPuestoId(UUID puestoId) { this.puestoId = puestoId; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public String getEstado() { return estado; }
    public LocalDate getFechaCese() { return fechaCese; }
    public String getMotivoCese() { return motivoCese; }
    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public String getRegimenLaboral() { return regimenLaboral; }
    public void setRegimenLaboral(String regimenLaboral) { this.regimenLaboral = regimenLaboral; }
    public String getSistemaPension() { return sistemaPension; }
    public void setSistemaPension(String sistemaPension) { this.sistemaPension = sistemaPension; }
    public String getAfp() { return afp; }
    public void setAfp(String afp) { this.afp = afp; }
    public String getCuspp() { return cuspp; }
    public void setCuspp(String cuspp) { this.cuspp = cuspp; }
    public String getTipoEmpleado() { return tipoEmpleado; }
    public void setTipoEmpleado(String tipoEmpleado) { this.tipoEmpleado = tipoEmpleado; }
    public LocalDate getFinPrevisto() { return finPrevisto; }
    public void setFinPrevisto(LocalDate finPrevisto) { this.finPrevisto = finPrevisto; }
    public String getFrecuenciaPago() { return frecuenciaPago; }
    public void setFrecuenciaPago(String frecuenciaPago) { this.frecuenciaPago = frecuenciaPago; }
    public Integer getDiaPago() { return diaPago; }
    public void setDiaPago(Integer diaPago) { this.diaPago = diaPago; }
    public LocalDate getInicioPagos() { return inicioPagos; }
    public void setInicioPagos(LocalDate inicioPagos) { this.inicioPagos = inicioPagos; }

    /** Verdadero si la fecha está entre el ingreso y el cese (o el ingreso en adelante si sigue activo). */
    public boolean enVinculo(LocalDate fecha) {
        return !fecha.isBefore(fechaIngreso) && (fechaCese == null || !fecha.isAfter(fechaCese));
    }
}
