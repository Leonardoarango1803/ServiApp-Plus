package pe.gestion.inventario.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Saldo de un producto en un almacén y, opcionalmente, una ubicación. Solo lo modifica el motor de inventario. */
@Entity
@Table(name = "stock")
public class Stock {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID productoId;
    private UUID almacenId;
    private UUID ubicacionId;
    private BigDecimal cantidad = BigDecimal.ZERO;

    protected Stock() {}

    public Stock(UUID productoId, UUID almacenId, UUID ubicacionId) {
        this.productoId = productoId;
        this.almacenId = almacenId;
        this.ubicacionId = ubicacionId;
    }

    public UUID getId() { return id; }
    public UUID getProductoId() { return productoId; }
    public UUID getAlmacenId() { return almacenId; }
    public UUID getUbicacionId() { return ubicacionId; }
    public BigDecimal getCantidad() { return cantidad; }
    public void setCantidad(BigDecimal cantidad) { this.cantidad = cantidad; }
}
