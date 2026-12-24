package pe.gestion.catalogo.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Un cambio del precio de un producto: anterior, nuevo, origen y motivo. Con {@code sedeId} es el precio de esa sede
 * (nuevo vacío = se quitó); sin ella, el precio base.
 */
@Entity
@Table(name = "producto_precio_historial")
public class PrecioHistorial {

    @Id
    private UUID id;
    private UUID productoId;
    private BigDecimal anterior;
    private BigDecimal nuevo;
    private String origen;
    private String motivo;
    private UUID usuarioId;
    private OffsetDateTime registradoEn;
    private UUID sedeId;

    protected PrecioHistorial() {}

    public PrecioHistorial(UUID productoId, BigDecimal anterior, BigDecimal nuevo, String origen, String motivo,
                           UUID usuarioId) {
        this.id = UUID.randomUUID();
        this.productoId = productoId;
        this.anterior = anterior;
        this.nuevo = nuevo;
        this.origen = origen;
        this.motivo = motivo;
        this.usuarioId = usuarioId;
        this.registradoEn = OffsetDateTime.now();
    }

    public PrecioHistorial(UUID productoId, UUID sedeId, BigDecimal anterior, BigDecimal nuevo, String origen,
                           String motivo, UUID usuarioId) {
        this(productoId, anterior, nuevo, origen, motivo, usuarioId);
        this.sedeId = sedeId;
    }

    public UUID getId() { return id; }
    public UUID getProductoId() { return productoId; }
    public BigDecimal getAnterior() { return anterior; }
    public BigDecimal getNuevo() { return nuevo; }
    public String getOrigen() { return origen; }
    public String getMotivo() { return motivo; }
    public UUID getUsuarioId() { return usuarioId; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
    public UUID getSedeId() { return sedeId; }
}
