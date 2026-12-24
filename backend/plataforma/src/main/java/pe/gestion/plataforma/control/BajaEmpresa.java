package pe.gestion.plataforma.control;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** La baja de una empresa: su plazo de retiro y los pasos de su eliminación definitiva. */
@Entity
@Table(name = "baja_empresa", schema = "plataforma")
public class BajaEmpresa {

    public static final String EMPRESA = "EMPRESA";
    public static final String OPERADOR = "OPERADOR";
    public static final String AUTOMATICA = "AUTOMATICA";

    public static final String VIGENTE = "VIGENTE";
    public static final String REVERTIDA = "REVERTIDA";
    public static final String ELIMINADA = "ELIMINADA";

    @Id
    private UUID id;
    private UUID empresaId;
    private String origen;
    private String motivo;
    private UUID autorId;
    private String estadoAnterior;
    private OffsetDateTime fecha = OffsetDateTime.now();
    private LocalDate eliminarDesde;
    private String estado;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> pasos = new ArrayList<>();
    private String error;
    private OffsetDateTime revertidaEn;
    private OffsetDateTime eliminadaEn;

    protected BajaEmpresa() {}

    public BajaEmpresa(UUID empresaId, String origen, String motivo, UUID autorId, String estadoAnterior,
                       LocalDate eliminarDesde) {
        this.id = UUID.randomUUID();
        this.empresaId = empresaId;
        this.origen = origen;
        this.motivo = motivo;
        this.autorId = autorId;
        this.estadoAnterior = estadoAnterior;
        this.eliminarDesde = eliminarDesde;
        this.estado = VIGENTE;
    }

    public boolean pasoHecho(String paso) { return pasos.contains(paso); }

    public void marcarPaso(String paso) {
        if (!pasos.contains(paso)) {
            List<String> nuevos = new ArrayList<>(pasos);
            nuevos.add(paso);
            pasos = nuevos;
        }
    }

    public void registrarError(String error) { this.error = error; }

    public void revertir() {
        estado = REVERTIDA;
        revertidaEn = OffsetDateTime.now();
    }

    public void eliminada() {
        estado = ELIMINADA;
        error = null;
        eliminadaEn = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public String getOrigen() { return origen; }
    public String getMotivo() { return motivo; }
    public UUID getAutorId() { return autorId; }
    public String getEstadoAnterior() { return estadoAnterior; }
    public OffsetDateTime getFecha() { return fecha; }
    public LocalDate getEliminarDesde() { return eliminarDesde; }
    public String getEstado() { return estado; }
    public List<String> getPasos() { return pasos; }
    public String getError() { return error; }
    public OffsetDateTime getRevertidaEn() { return revertidaEn; }
    public OffsetDateTime getEliminadaEn() { return eliminadaEn; }
}
