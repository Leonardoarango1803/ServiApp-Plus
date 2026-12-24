package pe.gestion.plataforma.datos;

import java.time.OffsetDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Estado de un módulo dentro de la base de la empresa. ACTIVO = visible y funcional. */
@Entity
@Table(name = "modulo_empresa")
public class ModuloEmpresa {

    public static final String ACTIVO = "ACTIVO";
    public static final String INACTIVO = "INACTIVO";

    @Id
    private String codigo;
    private String estado;
    private boolean contratado;
    private OffsetDateTime actualizadoEn;

    protected ModuloEmpresa() {}

    public ModuloEmpresa(String codigo, String estado, boolean contratado) {
        this.codigo = codigo;
        this.estado = estado;
        this.contratado = contratado;
    }

    @PrePersist
    @PreUpdate
    void marcar() { actualizadoEn = OffsetDateTime.now(); }

    public boolean activo() { return ACTIVO.equals(estado); }

    public String getCodigo() { return codigo; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public boolean isContratado() { return contratado; }
    public void setContratado(boolean contratado) { this.contratado = contratado; }
    public OffsetDateTime getActualizadoEn() { return actualizadoEn; }
}
