package pe.gestion.compras.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Historial de una recepción: cambios de estado, observaciones y diferencias. */
@Entity
@Table(name = "recepcion_evento")
public class RecepcionEvento {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID recepcionId;
    private String tipo;
    private String nota;
    private UUID usuarioId;
    private OffsetDateTime registradoEn;

    public RecepcionEvento() {}

    public UUID getId() { return id; }
    public UUID getRecepcionId() { return recepcionId; }
    public void setRecepcionId(UUID recepcionId) { this.recepcionId = recepcionId; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
    public void setRegistradoEn(OffsetDateTime registradoEn) { this.registradoEn = registradoEn; }
}
