package pe.gestion.plataforma.control;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "empresa", schema = "plataforma")
public class Empresa {

    public enum Estado { PENDIENTE, ACTIVA, SUSPENDIDA, VENCIDA, ERROR_APROVISIONAMIENTO, DADA_DE_BAJA, ELIMINADA }

    @Id
    private UUID id;
    private String ruc;
    private String razonSocial;
    private String tipoContribuyente;
    private String rubro;
    private String correoContacto;
    private String telefono;
    @Enumerated(EnumType.STRING)
    private Estado estado;
    private UUID planId;
    private boolean prioritaria;
    private String nombreBd;
    private LocalDate venceEn;
    private OffsetDateTime activadaEn;
    private String error;
    private boolean enMantenimiento;
    private OffsetDateTime creadoEn = OffsetDateTime.now();
    private OffsetDateTime modificadoEn = OffsetDateTime.now();
    /** {@link #ORIGEN_REGISTRO} (registro público) o {@link #ORIGEN_PLATAFORMA} (operadores). */
    private String origen = ORIGEN_PLATAFORMA;
    /**
     * Falso en el registro público hasta que un operador lo verifique. Entre las empresas no ELIMINADA, a lo sumo una
     * tiene un mismo RUC verificado (índice {@code ux_empresa_ruc_verificado}).
     */
    private boolean rucVerificado = true;
    /** Huella SHA-256 del token con que el registro público consulta su estado; nula en las de la plataforma. */
    private String hashTokenRegistro;
    /** Huella SHA-256 de la clave de la IP del registro público (IPv4 o red /64); se borra a las 24 horas. */
    private String huellaIpRegistro;
    /** Huella SHA-256 del correo del administrador del registro público, normalizado; se borra a las 24 horas. */
    private String huellaCorreoRegistro;

    public static final String ORIGEN_REGISTRO = "REGISTRO";
    public static final String ORIGEN_PLATAFORMA = "PLATAFORMA";

    protected Empresa() {}

    public Empresa(String ruc, String razonSocial, String tipoContribuyente, String rubro, String correoContacto,
                   String telefono, UUID planId, boolean prioritaria) {
        this.id = UUID.randomUUID();
        this.ruc = ruc;
        this.razonSocial = razonSocial;
        this.tipoContribuyente = tipoContribuyente;
        this.rubro = rubro;
        this.correoContacto = correoContacto;
        this.telefono = telefono;
        this.planId = planId;
        this.prioritaria = prioritaria;
        this.estado = Estado.PENDIENTE;
        this.nombreBd = "emp_" + id.toString().replace("-", "");
    }

    @PreUpdate
    void alModificar() { modificadoEn = OffsetDateTime.now(); }

    public UUID getId() { return id; }
    public String getOrigen() { return origen; }
    public void setOrigen(String origen) { this.origen = origen; }
    public String getRuc() { return ruc; }
    public boolean isRucVerificado() { return rucVerificado; }
    public void setRucVerificado(boolean rucVerificado) { this.rucVerificado = rucVerificado; }
    public String getHashTokenRegistro() { return hashTokenRegistro; }
    public void setHashTokenRegistro(String hashTokenRegistro) { this.hashTokenRegistro = hashTokenRegistro; }
    public String getHuellaIpRegistro() { return huellaIpRegistro; }
    public String getHuellaCorreoRegistro() { return huellaCorreoRegistro; }
    public void setHuellasRegistro(String huellaIp, String huellaCorreo) {
        this.huellaIpRegistro = huellaIp;
        this.huellaCorreoRegistro = huellaCorreo;
    }
    public String getRazonSocial() { return razonSocial; }
    public String getTipoContribuyente() { return tipoContribuyente; }
    public String getRubro() { return rubro; }
    public String getCorreoContacto() { return correoContacto; }
    public String getTelefono() { return telefono; }
    public Estado getEstado() { return estado; }
    public void setEstado(Estado estado) { this.estado = estado; }
    public UUID getPlanId() { return planId; }
    public void setPlanId(UUID planId) { this.planId = planId; }
    public boolean isPrioritaria() { return prioritaria; }
    public String getNombreBd() { return nombreBd; }
    public void setNombreBd(String nombreBd) { this.nombreBd = nombreBd; }
    public boolean isEnMantenimiento() { return enMantenimiento; }
    public void setEnMantenimiento(boolean enMantenimiento) { this.enMantenimiento = enMantenimiento; }

    /** Borra los datos de contacto de una empresa eliminada. */
    public void borrarContacto() {
        this.correoContacto = null;
        this.telefono = null;
    }
    public LocalDate getVenceEn() { return venceEn; }
    public void setVenceEn(LocalDate venceEn) { this.venceEn = venceEn; }
    public OffsetDateTime getActivadaEn() { return activadaEn; }
    public void setActivadaEn(OffsetDateTime activadaEn) { this.activadaEn = activadaEn; }
    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
}
