package pe.gestion.ventas.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "reporte_diario_historial")
public class ReporteDiarioHistorial {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID reporteId;
    @JdbcTypeCode(SqlTypes.JSON)
    private String datosAnteriores;
    private UUID usuarioId;
    private OffsetDateTime fecha;
    private UUID sesionId;
    private String origen = MANUAL;

    public static final String MANUAL = "MANUAL";
    public static final String CIERRE = "CIERRE";
    public static final String CONSUMO = "CONSUMO";

    protected ReporteDiarioHistorial() {}

    public ReporteDiarioHistorial(UUID reporteId, String datosAnteriores, UUID usuarioId, UUID sesionId) {
        this(reporteId, datosAnteriores, usuarioId);
        this.sesionId = sesionId;
        this.origen = CIERRE;
    }

    public ReporteDiarioHistorial(UUID reporteId, String datosAnteriores, UUID usuarioId) {
        this.reporteId = reporteId;
        this.datosAnteriores = datosAnteriores;
        this.usuarioId = usuarioId;
        this.fecha = OffsetDateTime.now();
    }

    /** Cambio originado por un consumo del personal (registro o anulación). */
    public static ReporteDiarioHistorial deConsumo(UUID reporteId, String datosAnteriores, UUID usuarioId) {
        ReporteDiarioHistorial h = new ReporteDiarioHistorial(reporteId, datosAnteriores, usuarioId);
        h.origen = CONSUMO;
        return h;
    }

    public UUID getId() { return id; }
    public UUID getReporteId() { return reporteId; }
    public String getDatosAnteriores() { return datosAnteriores; }
    public UUID getUsuarioId() { return usuarioId; }
    public OffsetDateTime getFecha() { return fecha; }
    public UUID getSesionId() { return sesionId; }
    public String getOrigen() { return origen; }
}
