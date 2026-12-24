package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "parametro_global_historial", schema = "plataforma")
public class ParametroGlobalHistorial {

    @Id
    private UUID id = UUID.randomUUID();
    private String codigo;
    private String valorAnterior;
    private String valorNuevo;
    private UUID usuarioId;
    private OffsetDateTime fecha = OffsetDateTime.now();

    protected ParametroGlobalHistorial() {}

    public ParametroGlobalHistorial(String codigo, String valorAnterior, String valorNuevo, UUID usuarioId) {
        this.codigo = codigo;
        this.valorAnterior = valorAnterior;
        this.valorNuevo = valorNuevo;
        this.usuarioId = usuarioId;
    }

    public String getCodigo() { return codigo; }
    public String getValorAnterior() { return valorAnterior; }
    public String getValorNuevo() { return valorNuevo; }
    public UUID getUsuarioId() { return usuarioId; }
    public OffsetDateTime getFecha() { return fecha; }
}
