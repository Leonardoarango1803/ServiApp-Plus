package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Una acción de operador o un cambio automático sobre una empresa (solo lectura una vez registrado). */
@Entity
@Table(name = "empresa_evento", schema = "plataforma")
public class EmpresaEvento {

    @Id
    private UUID id;
    private UUID empresaId;
    private String tipo;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> detalle;
    private UUID operadorId;
    private OffsetDateTime fecha = OffsetDateTime.now();

    protected EmpresaEvento() {}

    public EmpresaEvento(UUID empresaId, String tipo, Map<String, Object> detalle, UUID operadorId) {
        this.id = UUID.randomUUID();
        this.empresaId = empresaId;
        this.tipo = tipo;
        this.detalle = detalle;
        this.operadorId = operadorId;
    }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public String getTipo() { return tipo; }
    public Map<String, Object> getDetalle() { return detalle; }
    public UUID getOperadorId() { return operadorId; }
    public OffsetDateTime getFecha() { return fecha; }
}
