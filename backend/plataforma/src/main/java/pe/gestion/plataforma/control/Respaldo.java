package pe.gestion.plataforma.control;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Un respaldo de la base y los archivos de una empresa. */
@Entity
@Table(name = "respaldo", schema = "plataforma")
public class Respaldo {

    public static final String AUTOMATICO = "AUTOMATICO";
    public static final String MANUAL = "MANUAL";
    public static final String PREVIO_RESTAURACION = "PREVIO_RESTAURACION";

    public static final String EN_CURSO = "EN_CURSO";
    public static final String COMPLETADO = "COMPLETADO";
    public static final String FALLIDO = "FALLIDO";
    public static final String INVALIDO = "INVALIDO";

    @Id
    private UUID id;
    private UUID empresaId;
    private String tipo;
    private String estado;
    private LocalDate dia;
    private String motivo;
    private UUID operadorId;
    private String archivo;
    private String versionEsquema;
    private Long tamano;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Long> filas;
    private Integer archivos;
    private Long tamanoArchivos;
    private String claveId;
    private String huella;
    private String error;
    private int intentos;
    private OffsetDateTime iniciadoEn;
    private OffsetDateTime creadoEn = OffsetDateTime.now();
    private OffsetDateTime terminadoEn;

    protected Respaldo() {}

    public Respaldo(UUID empresaId, String tipo, LocalDate dia, String motivo, UUID operadorId) {
        this.id = UUID.randomUUID();
        this.empresaId = empresaId;
        this.tipo = tipo;
        this.estado = EN_CURSO;
        this.dia = dia;
        this.motivo = motivo;
        this.operadorId = operadorId;
    }

    public void iniciar() {
        iniciadoEn = OffsetDateTime.now();
        intentos++;
    }

    /** Vuelve a la cola tras un reinicio de la aplicación. */
    public void reencolar() {
        iniciadoEn = null;
    }

    public void completar(String archivo, String versionEsquema, long tamano, Map<String, Long> filas, int archivos,
                          long tamanoArchivos, String claveId, String huella) {
        this.estado = COMPLETADO;
        this.archivo = archivo;
        this.versionEsquema = versionEsquema;
        this.tamano = tamano;
        this.filas = filas;
        this.archivos = archivos;
        this.tamanoArchivos = tamanoArchivos;
        this.claveId = claveId;
        this.huella = huella;
        this.error = null;
        this.terminadoEn = OffsetDateTime.now();
    }

    public void fallar(String error) {
        this.estado = FALLIDO;
        this.error = error;
        this.terminadoEn = OffsetDateTime.now();
    }

    public void invalidar(String error) {
        this.estado = INVALIDO;
        this.error = error;
    }

    public boolean restaurable() { return COMPLETADO.equals(estado); }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public String getTipo() { return tipo; }
    public String getEstado() { return estado; }
    public LocalDate getDia() { return dia; }
    public String getMotivo() { return motivo; }
    public UUID getOperadorId() { return operadorId; }
    public String getArchivo() { return archivo; }
    public String getVersionEsquema() { return versionEsquema; }
    public Long getTamano() { return tamano; }
    public Map<String, Long> getFilas() { return filas; }
    public Integer getArchivos() { return archivos; }
    public Long getTamanoArchivos() { return tamanoArchivos; }
    public String getClaveId() { return claveId; }
    public String getHuella() { return huella; }
    public String getError() { return error; }
    public int getIntentos() { return intentos; }
    public OffsetDateTime getIniciadoEn() { return iniciadoEn; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
    public OffsetDateTime getTerminadoEn() { return terminadoEn; }
}
