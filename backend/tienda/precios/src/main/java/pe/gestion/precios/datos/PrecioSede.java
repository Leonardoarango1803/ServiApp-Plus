package pe.gestion.precios.datos;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** Precio propio de un producto en una sede; sin fila rige el precio base. */
@Entity
@Table(name = "precio_sede")
@IdClass(PrecioSede.Clave.class)
public class PrecioSede {

    public record Clave(UUID productoId, UUID sedeId) implements Serializable {
        public Clave() {
            this(null, null);
        }
    }

    @Id
    private UUID productoId;
    @Id
    private UUID sedeId;
    private BigDecimal precio;
    private UUID modificadoPor;
    private OffsetDateTime modificadoEn;

    protected PrecioSede() {}

    public PrecioSede(UUID productoId, UUID sedeId, BigDecimal precio, UUID usuario) {
        this.productoId = productoId;
        this.sedeId = sedeId;
        cambiar(precio, usuario);
    }

    public void cambiar(BigDecimal precio, UUID usuario) {
        this.precio = precio;
        this.modificadoPor = usuario;
        this.modificadoEn = OffsetDateTime.now();
    }

    public UUID getProductoId() { return productoId; }
    public UUID getSedeId() { return sedeId; }
    public BigDecimal getPrecio() { return precio; }
    public UUID getModificadoPor() { return modificadoPor; }
    public OffsetDateTime getModificadoEn() { return modificadoEn; }
}
