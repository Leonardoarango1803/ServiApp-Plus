package pe.gestion.plataforma.datos;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Fila del registro de auditoría de la empresa. Solo se inserta: la base rechaza modificarla. */
@Entity
@Immutable
@Table(name = "auditoria")
public class RegistroAuditoriaFila {

    public static final String USUARIO = "USUARIO";
    public static final String SOPORTE = "SOPORTE";
    public static final String SISTEMA = "SISTEMA";
    public static final String SOLICITUD = "SOLICITUD";
    public static final String ACCION = "ACCION";

    @Id
    private UUID id = UUID.randomUUID();
    private OffsetDateTime fecha = OffsetDateTime.now();
    private String actor;
    private UUID usuarioId;
    private UUID operadorId;
    private UUID accesoSoporteId;
    private String tipo;
    private String modulo;
    private String accion;
    private String recursoTipo;
    private String recursoId;
    private UUID sedeId;
    private String metodo;
    private String ruta;
    private Integer estadoHttp;
    private String ip;
    private String idSolicitud;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<Map<String, Object>> cambios;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> detalle;

    protected RegistroAuditoriaFila() {}

    /** Quién hizo la acción. */
    public record Actor(String tipo, UUID usuarioId, UUID operadorId, UUID accesoSoporteId) {}

    /** Datos de la solicitud HTTP, si la hubo. */
    public record Solicitud(String metodo, String ruta, Integer estadoHttp, String ip, String idSolicitud) {
        public static final Solicitud NINGUNA = new Solicitud(null, null, null, null, null);
    }

    public RegistroAuditoriaFila(Actor actor, String tipo, String modulo, String accion, String recursoTipo,
                                 String recursoId, UUID sedeId, Solicitud solicitud, List<Map<String, Object>> cambios,
                                 Map<String, Object> detalle) {
        this.actor = actor.tipo();
        this.usuarioId = actor.usuarioId();
        this.operadorId = actor.operadorId();
        this.accesoSoporteId = actor.accesoSoporteId();
        this.tipo = tipo;
        this.modulo = modulo;
        this.accion = accion;
        this.recursoTipo = recursoTipo;
        this.recursoId = recursoId;
        this.sedeId = sedeId;
        this.metodo = solicitud.metodo();
        this.ruta = solicitud.ruta();
        this.estadoHttp = solicitud.estadoHttp();
        this.ip = solicitud.ip();
        this.idSolicitud = solicitud.idSolicitud();
        this.cambios = cambios == null || cambios.isEmpty() ? null : cambios;
        this.detalle = detalle == null || detalle.isEmpty() ? null : detalle;
    }

    public UUID getId() { return id; }
    public OffsetDateTime getFecha() { return fecha; }
    public String getActor() { return actor; }
    public UUID getUsuarioId() { return usuarioId; }
    public UUID getOperadorId() { return operadorId; }
    public UUID getAccesoSoporteId() { return accesoSoporteId; }
    public String getTipo() { return tipo; }
    public String getModulo() { return modulo; }
    public String getAccion() { return accion; }
    public String getRecursoTipo() { return recursoTipo; }
    public String getRecursoId() { return recursoId; }
    public UUID getSedeId() { return sedeId; }
    public String getMetodo() { return metodo; }
    public String getRuta() { return ruta; }
    public Integer getEstadoHttp() { return estadoHttp; }
    public String getIp() { return ip; }
    public String getIdSolicitud() { return idSolicitud; }
    public List<Map<String, Object>> getCambios() { return cambios; }
    public Map<String, Object> getDetalle() { return detalle; }
}
