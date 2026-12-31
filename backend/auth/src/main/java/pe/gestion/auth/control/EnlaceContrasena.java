package pe.gestion.auth.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Enlace de un solo uso para crear la contraseña; guarda solo la huella del token. */
@Entity
@Table(name = "enlace_contrasena", schema = "auth")
public class EnlaceContrasena {

    /** Primer acceso que entrega el equipo. */
    public static final String ACCESO = "ACCESO";
    /** Recuperación que pide la propia persona. */
    public static final String RECUPERACION = "RECUPERACION";
    /** Recuperación que pide un operador para otra persona. */
    public static final String OPERADOR = "OPERADOR";

    @Id
    private UUID id = UUID.randomUUID();
    private UUID usuarioId;
    private String hashToken;
    private OffsetDateTime expiraEn;
    private OffsetDateTime usadoEn;
    private OffsetDateTime anuladoEn;
    private OffsetDateTime creadoEn = OffsetDateTime.now();
    private String origen = ACCESO;
    private UUID pedidoPor;
    private String motivo;

    protected EnlaceContrasena() {}

    public EnlaceContrasena(UUID usuarioId, String hashToken, OffsetDateTime expiraEn) {
        this.usuarioId = usuarioId;
        this.hashToken = hashToken;
        this.expiraEn = expiraEn;
    }

    /** {@code operadorId} y {@code motivo} son nulos si la pidió la propia persona. */
    public static EnlaceContrasena deRecuperacion(UUID usuarioId, String hashToken, OffsetDateTime expiraEn,
                                                  UUID operadorId, String motivo) {
        EnlaceContrasena e = new EnlaceContrasena(usuarioId, hashToken, expiraEn);
        e.origen = operadorId == null ? RECUPERACION : OPERADOR;
        e.pedidoPor = operadorId;
        e.motivo = motivo;
        return e;
    }

    public boolean esDePrimerAcceso() { return ACCESO.equals(origen); }

    public boolean vigente(OffsetDateTime ahora) {
        return usadoEn == null && anuladoEn == null && expiraEn.isAfter(ahora);
    }

    public void usar(OffsetDateTime ahora) { this.usadoEn = ahora; }
    public void anular(OffsetDateTime ahora) { this.anuladoEn = ahora; }

    public UUID getId() { return id; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
    public UUID getUsuarioId() { return usuarioId; }
}
