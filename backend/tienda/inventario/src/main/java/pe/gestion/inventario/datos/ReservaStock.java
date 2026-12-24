package pe.gestion.inventario.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Cantidad apartada de un producto en un almacén hasta {@code venceEn}. */
@Entity
@Table(name = "reserva_stock")
public class ReservaStock {

    @Id
    private UUID id = UUID.randomUUID();
    private String referencia;
    private UUID productoId;
    private UUID almacenId;
    private BigDecimal cantidad;
    private OffsetDateTime venceEn;
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    protected ReservaStock() {}

    public ReservaStock(String referencia, UUID productoId, UUID almacenId, BigDecimal cantidad,
                        OffsetDateTime venceEn) {
        this.referencia = referencia;
        this.productoId = productoId;
        this.almacenId = almacenId;
        this.cantidad = cantidad;
        this.venceEn = venceEn;
    }

    public UUID getId() { return id; }
    public String getReferencia() { return referencia; }
    public UUID getProductoId() { return productoId; }
    public UUID getAlmacenId() { return almacenId; }
    public BigDecimal getCantidad() { return cantidad; }
    public OffsetDateTime getVenceEn() { return venceEn; }
    public void setVenceEn(OffsetDateTime venceEn) { this.venceEn = venceEn; }
}
