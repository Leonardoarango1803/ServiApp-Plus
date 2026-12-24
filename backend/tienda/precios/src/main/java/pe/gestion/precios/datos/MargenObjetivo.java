package pe.gestion.precios.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Margen objetivo de una categoría o de un producto (exactamente uno de los dos). */
@Entity
@Table(name = "margen_objetivo")
public class MargenObjetivo extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID categoriaId;
    private UUID productoId;
    private BigDecimal porcentaje;

    protected MargenObjetivo() {}

    public static MargenObjetivo deCategoria(UUID categoriaId, BigDecimal porcentaje) {
        MargenObjetivo m = new MargenObjetivo();
        m.categoriaId = categoriaId;
        m.porcentaje = porcentaje;
        return m;
    }

    public static MargenObjetivo deProducto(UUID productoId, BigDecimal porcentaje) {
        MargenObjetivo m = new MargenObjetivo();
        m.productoId = productoId;
        m.porcentaje = porcentaje;
        return m;
    }

    public UUID getId() { return id; }
    public UUID getCategoriaId() { return categoriaId; }
    public UUID getProductoId() { return productoId; }
    public BigDecimal getPorcentaje() { return porcentaje; }
    public void setPorcentaje(BigDecimal porcentaje) { this.porcentaje = porcentaje; }
}
