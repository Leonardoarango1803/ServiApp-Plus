package pe.gestion.catalogo.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "presentacion")
public class Presentacion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID productoId;
    private String nombre;
    private BigDecimal factor;

    protected Presentacion() {}

    public Presentacion(UUID productoId, String nombre, BigDecimal factor) {
        this.productoId = productoId;
        this.nombre = nombre;
        this.factor = factor;
    }

    public UUID getId() { return id; }
    public UUID getProductoId() { return productoId; }
    public String getNombre() { return nombre; }
    public BigDecimal getFactor() { return factor; }
}
