package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Registro de cada descarga de una exportación. */
@Entity
@Table(name = "exportacion_descarga", schema = "plataforma")
public class ExportacionDescarga {

    @Id
    private UUID id;
    private UUID exportacionId;
    private UUID usuarioId;
    private OffsetDateTime fecha = OffsetDateTime.now();

    protected ExportacionDescarga() {}

    public ExportacionDescarga(UUID exportacionId, UUID usuarioId) {
        this.id = UUID.randomUUID();
        this.exportacionId = exportacionId;
        this.usuarioId = usuarioId;
    }

    public UUID getId() { return id; }
    public UUID getExportacionId() { return exportacionId; }
    public UUID getUsuarioId() { return usuarioId; }
    public OffsetDateTime getFecha() { return fecha; }
}
