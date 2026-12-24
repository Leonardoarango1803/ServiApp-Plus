package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Versión del esquema aplicada a la base de una empresa. */
@Entity
@Table(name = "empresa_esquema", schema = "plataforma")
public class EmpresaEsquema {

    public static final String OK = "OK";
    public static final String FALLIDA = "FALLIDA";

    @Id
    private UUID empresaId;
    private String version;
    private String estado;
    private String error;
    private OffsetDateTime actualizadoEn = OffsetDateTime.now();

    protected EmpresaEsquema() {}

    public EmpresaEsquema(UUID empresaId) {
        this.empresaId = empresaId;
    }

    public void exito(String version) {
        this.version = version;
        this.estado = OK;
        this.error = null;
        this.actualizadoEn = OffsetDateTime.now();
    }

    public void fallo(String error) {
        this.estado = FALLIDA;
        this.error = error;
        this.actualizadoEn = OffsetDateTime.now();
    }

    public UUID getEmpresaId() { return empresaId; }
    public String getVersion() { return version; }
    public String getEstado() { return estado; }
    public String getError() { return error; }
}
