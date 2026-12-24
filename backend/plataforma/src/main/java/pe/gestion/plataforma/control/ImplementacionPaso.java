package pe.gestion.plataforma.control;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** Paso del checklist resuelto a mano: completo (manual) u omitido. */
@Entity
@Table(name = "implementacion_paso", schema = "plataforma")
@IdClass(ImplementacionPaso.Clave.class)
public class ImplementacionPaso {

    public record Clave(UUID empresaId, String paso) implements Serializable {
        public Clave() { this(null, null); }
    }

    @Id
    private UUID empresaId;
    @Id
    private String paso;
    private String estado;
    private String nota;
    private UUID operadorId;
    private OffsetDateTime fecha = OffsetDateTime.now();

    protected ImplementacionPaso() {}

    public ImplementacionPaso(UUID empresaId, String paso) {
        this.empresaId = empresaId;
        this.paso = paso;
    }

    public void resolver(String estado, String nota, UUID operadorId) {
        this.estado = estado;
        this.nota = nota;
        this.operadorId = operadorId;
        this.fecha = OffsetDateTime.now();
    }

    public UUID getEmpresaId() { return empresaId; }
    public String getPaso() { return paso; }
    public String getEstado() { return estado; }
    public String getNota() { return nota; }
    public UUID getOperadorId() { return operadorId; }
    public OffsetDateTime getFecha() { return fecha; }
}
