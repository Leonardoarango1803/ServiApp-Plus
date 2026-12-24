package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "trabajo_aprovisionamiento", schema = "plataforma")
public class TrabajoAprovisionamiento {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String EN_PROCESO = "EN_PROCESO";
    public static final String COMPLETADO = "COMPLETADO";
    public static final String ERROR = "ERROR";

    @Id
    private UUID id;
    private UUID empresaId;
    private int prioridad;
    private String estado;
    private int intentos;
    private UUID administrador;
    private String error;
    private OffsetDateTime creadoEn = OffsetDateTime.now();
    private OffsetDateTime actualizadoEn = OffsetDateTime.now();

    protected TrabajoAprovisionamiento() {}

    public TrabajoAprovisionamiento(UUID empresaId, int prioridad, UUID administrador) {
        this.id = UUID.randomUUID();
        this.empresaId = empresaId;
        this.prioridad = prioridad;
        this.administrador = administrador;
        this.estado = PENDIENTE;
    }

    @PreUpdate
    void alModificar() { actualizadoEn = OffsetDateTime.now(); }

    public void iniciar() { estado = EN_PROCESO; intentos++; }
    public void completar() { estado = COMPLETADO; error = null; }
    public void fallar(String mensaje) { estado = ERROR; error = mensaje; }
    public void reencolar() { estado = PENDIENTE; }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public int getPrioridad() { return prioridad; }
    public String getEstado() { return estado; }
    public int getIntentos() { return intentos; }
    public UUID getAdministrador() { return administrador; }
    public String getError() { return error; }
}
