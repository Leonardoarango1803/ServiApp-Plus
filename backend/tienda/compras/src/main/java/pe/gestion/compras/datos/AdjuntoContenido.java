package pe.gestion.compras.datos;

import java.util.UUID;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Bytes de un adjunto, en una tabla aparte para no cargarlos al listar. */
@Entity
@Table(name = "adjunto_contenido")
public class AdjuntoContenido {

    @Id
    @Column(name = "adjunto_id")
    private UUID adjuntoId;

    @Basic(fetch = FetchType.LAZY)
    private byte[] contenido;

    protected AdjuntoContenido() {}

    public AdjuntoContenido(UUID adjuntoId, byte[] contenido) {
        this.adjuntoId = adjuntoId;
        this.contenido = contenido;
    }

    public UUID getAdjuntoId() { return adjuntoId; }
    public byte[] getContenido() { return contenido; }
}
