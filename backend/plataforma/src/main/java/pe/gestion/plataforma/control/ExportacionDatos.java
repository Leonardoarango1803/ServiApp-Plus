package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Una exportación de los datos de una empresa pedida por ella misma. */
@Entity
@Table(name = "exportacion_datos", schema = "plataforma")
public class ExportacionDatos {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String EN_CURSO = "EN_CURSO";
    public static final String LISTA = "LISTA";
    public static final String FALLIDA = "FALLIDA";
    public static final String VENCIDA = "VENCIDA";

    @Id
    private UUID id;
    private UUID empresaId;
    private UUID usuarioId;
    private String estado;
    private String archivo;
    private Long tamano;
    private String error;
    private int intentos;
    private OffsetDateTime creadoEn = OffsetDateTime.now();
    private OffsetDateTime terminadoEn;
    private OffsetDateTime venceEn;

    protected ExportacionDatos() {}

    public ExportacionDatos(UUID empresaId, UUID usuarioId) {
        this.id = UUID.randomUUID();
        this.empresaId = empresaId;
        this.usuarioId = usuarioId;
        this.estado = PENDIENTE;
    }

    public void iniciar() { estado = EN_CURSO; intentos++; }
    public void reencolar() { estado = PENDIENTE; }

    public void completar(String archivo, long tamano, OffsetDateTime venceEn) {
        this.estado = LISTA;
        this.archivo = archivo;
        this.tamano = tamano;
        this.terminadoEn = OffsetDateTime.now();
        this.venceEn = venceEn;
        this.error = null;
    }

    public void fallar(String error) {
        this.estado = FALLIDA;
        this.error = error;
        this.terminadoEn = OffsetDateTime.now();
    }

    public void vencer() {
        this.estado = VENCIDA;
        this.archivo = null;
    }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public UUID getUsuarioId() { return usuarioId; }
    public String getEstado() { return estado; }
    public String getArchivo() { return archivo; }
    public Long getTamano() { return tamano; }
    public String getError() { return error; }
    public int getIntentos() { return intentos; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
    public OffsetDateTime getTerminadoEn() { return terminadoEn; }
    public OffsetDateTime getVenceEn() { return venceEn; }
}
