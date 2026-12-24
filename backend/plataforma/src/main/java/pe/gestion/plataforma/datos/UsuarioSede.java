package pe.gestion.plataforma.datos;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** Sede asignada a un usuario de la empresa; una de ellas es su sede por defecto. */
@Entity
@Table(name = "usuario_sede")
@IdClass(UsuarioSede.Clave.class)
public class UsuarioSede {

    public record Clave(UUID usuarioId, UUID sedeId) implements Serializable {
        public Clave() { this(null, null); }
    }

    @Id
    private UUID usuarioId;
    @Id
    private UUID sedeId;
    private boolean porDefecto;

    protected UsuarioSede() {}

    public UsuarioSede(UUID usuarioId, UUID sedeId, boolean porDefecto) {
        this.usuarioId = usuarioId;
        this.sedeId = sedeId;
        this.porDefecto = porDefecto;
    }

    public UUID getUsuarioId() { return usuarioId; }
    public UUID getSedeId() { return sedeId; }
    public boolean isPorDefecto() { return porDefecto; }
    public void setPorDefecto(boolean porDefecto) { this.porDefecto = porDefecto; }
}
