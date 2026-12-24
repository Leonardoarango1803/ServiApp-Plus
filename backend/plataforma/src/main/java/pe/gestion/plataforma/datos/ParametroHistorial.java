package pe.gestion.plataforma.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "parametro_historial")
public class ParametroHistorial {

    @Id
    private UUID id = UUID.randomUUID();
    private String codigo;
    private UUID sedeId;
    private String valorAnterior;
    private String valorNuevo;
    private UUID usuarioId;
    private OffsetDateTime fecha = OffsetDateTime.now();

    protected ParametroHistorial() {}

    public ParametroHistorial(String codigo, UUID sedeId, String valorAnterior, String valorNuevo, UUID usuarioId) {
        this.codigo = codigo;
        this.sedeId = sedeId;
        this.valorAnterior = valorAnterior;
        this.valorNuevo = valorNuevo;
        this.usuarioId = usuarioId;
    }

    public String getCodigo() { return codigo; }
    public UUID getSedeId() { return sedeId; }
    public String getValorAnterior() { return valorAnterior; }
    public String getValorNuevo() { return valorNuevo; }
    public UUID getUsuarioId() { return usuarioId; }
    public OffsetDateTime getFecha() { return fecha; }
}
