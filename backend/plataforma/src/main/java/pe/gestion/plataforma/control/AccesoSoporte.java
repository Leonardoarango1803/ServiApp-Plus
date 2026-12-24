package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Acceso temporal de un operador a una empresa. */
@Entity
@Table(name = "acceso_soporte", schema = "plataforma")
public class AccesoSoporte {

    public static final String LECTURA = "LECTURA";
    public static final String COMPLETO = "COMPLETO";

    @Id
    private UUID id;
    private UUID empresaId;
    private UUID operadorId;
    private String motivo;
    private String modo;
    private OffsetDateTime inicio;
    private OffsetDateTime fin;
    private OffsetDateTime cerradoEn;
    private boolean cerradoPorOperador;
    private UUID revocadoPorUsuario;
    private String motivoCierre;

    protected AccesoSoporte() {}

    public AccesoSoporte(UUID empresaId, UUID operadorId, String motivo, String modo, int minutos) {
        this.id = UUID.randomUUID();
        this.empresaId = empresaId;
        this.operadorId = operadorId;
        this.motivo = motivo;
        this.modo = modo;
        this.inicio = OffsetDateTime.now();
        this.fin = inicio.plusMinutes(minutos);
    }

    /** ABIERTO, VENCIDO, CERRADO (por el operador) o REVOCADO (por la empresa). */
    public String estado(OffsetDateTime ahora) {
        if (revocadoPorUsuario != null) return "REVOCADO";
        if (cerradoEn != null) return "CERRADO";
        return ahora.isBefore(fin) ? "ABIERTO" : "VENCIDO";
    }

    public boolean abierto(OffsetDateTime ahora) {
        return "ABIERTO".equals(estado(ahora));
    }

    public void cerrar() {
        this.cerradoEn = OffsetDateTime.now();
        this.cerradoPorOperador = true;
    }

    /** Cierre por la plataforma, no por el operador ni la empresa (por ejemplo, el operador fue desactivado). */
    public void cerrarPor(String motivo) {
        this.cerradoEn = OffsetDateTime.now();
        this.motivoCierre = motivo;
    }

    public void revocar(UUID usuario) {
        this.cerradoEn = OffsetDateTime.now();
        this.revocadoPorUsuario = usuario;
    }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public UUID getOperadorId() { return operadorId; }
    public String getMotivo() { return motivo; }
    public String getModo() { return modo; }
    public OffsetDateTime getInicio() { return inicio; }
    public OffsetDateTime getFin() { return fin; }
    public OffsetDateTime getCerradoEn() { return cerradoEn; }
    public UUID getRevocadoPorUsuario() { return revocadoPorUsuario; }
    public String getMotivoCierre() { return motivoCierre; }
}
