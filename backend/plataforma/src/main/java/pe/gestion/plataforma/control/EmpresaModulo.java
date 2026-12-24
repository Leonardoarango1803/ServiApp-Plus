package pe.gestion.plataforma.control;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** Módulo contratado por una empresa: fuente de verdad del acceso. */
@Entity
@Table(name = "empresa_modulo", schema = "plataforma")
@IdClass(EmpresaModulo.Clave.class)
public class EmpresaModulo {

    public static final String ORIGEN_PLAN = "PLAN";
    public static final String ORIGEN_ADICIONAL = "ADICIONAL";

    public record Clave(UUID empresaId, String modulo) implements Serializable {
        public Clave() { this(null, null); }
    }

    @Id
    private UUID empresaId;
    @Id
    private String modulo;
    private String origen;
    private LocalDate inicio;
    private LocalDate fin;

    protected EmpresaModulo() {}

    public EmpresaModulo(UUID empresaId, String modulo, String origen, LocalDate inicio, LocalDate fin) {
        this.empresaId = empresaId;
        this.modulo = modulo;
        this.origen = origen;
        this.inicio = inicio;
        this.fin = fin;
    }

    public boolean vigente(LocalDate hoy) {
        return !inicio.isAfter(hoy) && (fin == null || !fin.isBefore(hoy));
    }

    public UUID getEmpresaId() { return empresaId; }
    public String getModulo() { return modulo; }
    public String getOrigen() { return origen; }
    public void setOrigen(String origen) { this.origen = origen; }
    public LocalDate getInicio() { return inicio; }
    public void setInicio(LocalDate inicio) { this.inicio = inicio; }
    public LocalDate getFin() { return fin; }
    public void setFin(LocalDate fin) { this.fin = fin; }
}
