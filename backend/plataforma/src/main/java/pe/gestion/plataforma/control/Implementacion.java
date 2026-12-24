package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Estado de la puesta en marcha de una empresa. */
@Entity
@Table(name = "implementacion", schema = "plataforma")
public class Implementacion {

    public static final String EN_CURSO = "EN_CURSO";
    public static final String COMPLETA = "COMPLETA";

    @Id
    private UUID empresaId;
    private UUID responsableId;
    private String estado = EN_CURSO;
    private int resueltos;
    private int aplicables;
    private OffsetDateTime completadaEn;

    protected Implementacion() {}

    public Implementacion(UUID empresaId) {
        this.empresaId = empresaId;
    }

    /** Guarda el avance; la implementación queda completa la primera vez que se resuelve todo. */
    public boolean avance(int resueltos, int aplicables) {
        this.resueltos = resueltos;
        this.aplicables = aplicables;
        if (!COMPLETA.equals(estado) && aplicables > 0 && resueltos >= aplicables) {
            estado = COMPLETA;
            completadaEn = OffsetDateTime.now();
            return true;
        }
        return false;
    }

    public UUID getEmpresaId() { return empresaId; }
    public UUID getResponsableId() { return responsableId; }
    public void setResponsableId(UUID responsableId) { this.responsableId = responsableId; }
    public String getEstado() { return estado; }
    public int getResueltos() { return resueltos; }
    public int getAplicables() { return aplicables; }
    public OffsetDateTime getCompletadaEn() { return completadaEn; }
}
