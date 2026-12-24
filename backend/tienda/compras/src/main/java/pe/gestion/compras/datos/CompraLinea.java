package pe.gestion.compras.datos;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Línea de una compra; puede ligarse a un producto y a una línea del pedido de origen. */
@Entity
@Table(name = "compra_linea")
public class CompraLinea {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID compraId;
    private Integer orden;
    private String descripcion;
    private UUID productoId;
    private BigDecimal cantidad;
    private BigDecimal costoUnitario;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> tallas;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> colores;
    private UUID pedidoLineaId;

    public CompraLinea() {}

    public UUID getId() { return id; }
    public UUID getCompraId() { return compraId; }
    public void setCompraId(UUID compraId) { this.compraId = compraId; }
    public Integer getOrden() { return orden; }
    public void setOrden(Integer orden) { this.orden = orden; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public UUID getProductoId() { return productoId; }
    public void setProductoId(UUID productoId) { this.productoId = productoId; }
    public BigDecimal getCantidad() { return cantidad; }
    public void setCantidad(BigDecimal cantidad) { this.cantidad = cantidad; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public void setCostoUnitario(BigDecimal costoUnitario) { this.costoUnitario = costoUnitario; }
    public List<String> getTallas() { return tallas; }
    public void setTallas(List<String> tallas) { this.tallas = tallas; }
    public List<String> getColores() { return colores; }
    public void setColores(List<String> colores) { this.colores = colores; }
    public UUID getPedidoLineaId() { return pedidoLineaId; }
    public void setPedidoLineaId(UUID pedidoLineaId) { this.pedidoLineaId = pedidoLineaId; }
}
