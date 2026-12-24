package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** La restauración de un respaldo de una empresa en una base nueva. */
@Entity
@Table(name = "restauracion", schema = "plataforma")
public class Restauracion {

    public static final String EN_CURSO = "EN_CURSO";
    public static final String COMPLETADA = "COMPLETADA";
    public static final String FALLIDA = "FALLIDA";

    @Id
    private UUID id;
    private UUID empresaId;
    private UUID respaldoId;
    private UUID respaldoPrevioId;
    private String estado;
    private String motivo;
    private UUID operadorId;
    private String baseAnterior;
    private String baseNueva;
    private OffsetDateTime anteriorEliminadaEn;
    private String error;
    private OffsetDateTime iniciadoEn;
    private OffsetDateTime creadoEn = OffsetDateTime.now();
    private OffsetDateTime terminadoEn;

    protected Restauracion() {}

    public Restauracion(UUID empresaId, UUID respaldoId, String motivo, UUID operadorId) {
        this.id = UUID.randomUUID();
        this.empresaId = empresaId;
        this.respaldoId = respaldoId;
        this.estado = EN_CURSO;
        this.motivo = motivo;
        this.operadorId = operadorId;
    }

    public void iniciar() { iniciadoEn = OffsetDateTime.now(); }
    public void setRespaldoPrevioId(UUID id) { this.respaldoPrevioId = id; }
    public void setBaseNueva(String baseNueva) { this.baseNueva = baseNueva; }

    public void completar(String baseAnterior) {
        this.estado = COMPLETADA;
        this.baseAnterior = baseAnterior;
        this.terminadoEn = OffsetDateTime.now();
    }

    public void fallar(String error) {
        this.estado = FALLIDA;
        this.error = error;
        this.terminadoEn = OffsetDateTime.now();
    }

    public void anteriorEliminada() { this.anteriorEliminadaEn = OffsetDateTime.now(); }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public UUID getRespaldoId() { return respaldoId; }
    public UUID getRespaldoPrevioId() { return respaldoPrevioId; }
    public String getEstado() { return estado; }
    public String getMotivo() { return motivo; }
    public UUID getOperadorId() { return operadorId; }
    public String getBaseAnterior() { return baseAnterior; }
    public String getBaseNueva() { return baseNueva; }
    public OffsetDateTime getAnteriorEliminadaEn() { return anteriorEliminadaEn; }
    public String getError() { return error; }
    public OffsetDateTime getIniciadoEn() { return iniciadoEn; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
    public OffsetDateTime getTerminadoEn() { return terminadoEn; }
}
