package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Registro de un módulo marcado ACTIVO en la base de la empresa sin estar contratado. */
@Entity
@Table(name = "inconsistencia_modulo", schema = "plataforma")
public class InconsistenciaModulo {

    @Id
    private UUID id = UUID.randomUUID();
    private UUID empresaId;
    private String modulo;
    private String detalle;
    private OffsetDateTime fecha = OffsetDateTime.now();

    protected InconsistenciaModulo() {}

    public InconsistenciaModulo(UUID empresaId, String modulo, String detalle) {
        this.empresaId = empresaId;
        this.modulo = modulo;
        this.detalle = detalle;
    }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public String getModulo() { return modulo; }
    public String getDetalle() { return detalle; }
    public OffsetDateTime getFecha() { return fecha; }
}
