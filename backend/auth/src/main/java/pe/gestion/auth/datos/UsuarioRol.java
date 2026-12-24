package pe.gestion.auth.datos;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@Table(name = "usuario_rol")
@IdClass(UsuarioRol.Clave.class)
public class UsuarioRol {

    public record Clave(UUID usuarioId, UUID rolId) implements Serializable {
        public Clave() { this(null, null); }
    }

    @Id
    private UUID usuarioId;
    @Id
    private UUID rolId;

    protected UsuarioRol() {}

    public UsuarioRol(UUID usuarioId, UUID rolId) {
        this.usuarioId = usuarioId;
        this.rolId = rolId;
    }

    public UUID getUsuarioId() { return usuarioId; }
    public UUID getRolId() { return rolId; }
}
