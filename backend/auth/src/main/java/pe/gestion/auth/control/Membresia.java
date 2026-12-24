package pe.gestion.auth.control;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import org.hibernate.annotations.DynamicUpdate;

/**
 * Membresía de un usuario en una empresa. Se actualiza solo con las columnas cambiadas: la versión la sube una sentencia
 * atómica ({@link MembresiaRepositorio#subirVersion}) y un guardado de la entidad no debe volver a escribirla.
 */
@DynamicUpdate
@Entity
@Table(name = "membresia", schema = "auth")
@IdClass(Membresia.Clave.class)
public class Membresia {

    public record Clave(UUID usuarioId, UUID empresaId) implements Serializable {
        public Clave() { this(null, null); }
    }

    @Id
    private UUID usuarioId;
    @Id
    private UUID empresaId;
    private boolean activo = true;
    private boolean pendiente;
    /** Sube con cada cambio de estado o de permisos; el token de empresa la lleva y debe coincidir. */
    private int version;
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    protected Membresia() {}

    public Membresia(UUID usuarioId, UUID empresaId) {
        this.usuarioId = usuarioId;
        this.empresaId = empresaId;
    }

    public UUID getUsuarioId() { return usuarioId; }
    public UUID getEmpresaId() { return empresaId; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public boolean isPendiente() { return pendiente; }
    public int getVersion() { return version; }

    /** Deja la membresía esperando la aceptación de una invitación. */
    public void marcarPendiente() {
        this.activo = false;
        this.pendiente = true;
    }

    /** Activa la membresía al aceptar la invitación. */
    public void aceptar() {
        this.pendiente = false;
        this.activo = true;
    }

    /** Quita la invitación sin aceptar. */
    public void cancelar() {
        this.pendiente = false;
        this.activo = false;
    }
}
