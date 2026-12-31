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
    /** Orden en que se dio el rol a la persona, desde 1: el primero es su rol principal. */
    private int orden;

    protected UsuarioRol() {}

    public UsuarioRol(UUID usuarioId, UUID rolId, int orden) {
        this.usuarioId = usuarioId;
        this.rolId = rolId;
        this.orden = orden;
    }

    public UUID getUsuarioId() { return usuarioId; }
    public UUID getRolId() { return rolId; }
    public int getOrden() { return orden; }
}
