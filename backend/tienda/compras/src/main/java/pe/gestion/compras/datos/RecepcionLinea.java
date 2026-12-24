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

/** Línea esperada o no esperada de una recepción, con su conteo. */
@Entity
@Table(name = "recepcion_linea")
public class RecepcionLinea {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID recepcionId;
    private Integer orden;
    private boolean esperada;
    private UUID compraLineaId;
    private UUID pedidoLineaId;
    private String descripcion;
    private UUID productoId;
    private BigDecimal cantidadEsperada;
    private BigDecimal costoUnitario;
    private BigDecimal cantidadContada;
    private String partes;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> tallas;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> colores;

    public RecepcionLinea() {}

    public UUID getId() { return id; }
    public UUID getRecepcionId() { return recepcionId; }
    public void setRecepcionId(UUID recepcionId) { this.recepcionId = recepcionId; }
    public Integer getOrden() { return orden; }
    public void setOrden(Integer orden) { this.orden = orden; }
    public boolean isEsperada() { return esperada; }
    public void setEsperada(boolean esperada) { this.esperada = esperada; }
    public UUID getCompraLineaId() { return compraLineaId; }
    public void setCompraLineaId(UUID compraLineaId) { this.compraLineaId = compraLineaId; }
    public UUID getPedidoLineaId() { return pedidoLineaId; }
    public void setPedidoLineaId(UUID pedidoLineaId) { this.pedidoLineaId = pedidoLineaId; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public UUID getProductoId() { return productoId; }
    public void setProductoId(UUID productoId) { this.productoId = productoId; }
    public BigDecimal getCantidadEsperada() { return cantidadEsperada; }
    public void setCantidadEsperada(BigDecimal cantidadEsperada) { this.cantidadEsperada = cantidadEsperada; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public void setCostoUnitario(BigDecimal costoUnitario) { this.costoUnitario = costoUnitario; }
    public BigDecimal getCantidadContada() { return cantidadContada; }
    public void setCantidadContada(BigDecimal cantidadContada) { this.cantidadContada = cantidadContada; }
    public String getPartes() { return partes; }
    public void setPartes(String partes) { this.partes = partes; }
    public List<String> getTallas() { return tallas; }
    public void setTallas(List<String> tallas) { this.tallas = tallas; }
    public List<String> getColores() { return colores; }
    public void setColores(List<String> colores) { this.colores = colores; }
}
