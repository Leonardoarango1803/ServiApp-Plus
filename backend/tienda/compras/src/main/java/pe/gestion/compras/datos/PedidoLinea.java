package pe.gestion.compras.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Línea de la lista de faltantes o de un pedido, con su seguimiento, decisión de cierre y trazabilidad. */
@Entity
@Table(name = "pedido_linea")
public class PedidoLinea {
    public static final String PENDIENTE = "PENDIENTE";
    public static final String COMPRADO = "COMPRADO";
    public static final String COMPRADO_PARCIAL = "COMPRADO_PARCIAL";
    public static final String NO_COMPRADO = "NO_COMPRADO";
    public static final String DESISTIDO = "DESISTIDO";
    public static final String TRASLADAR = "TRASLADAR";
    public static final String DESISTIR = "DESISTIR";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID pedidoId;
    private Integer orden;
    private String descripcion;
    private BigDecimal cantidad;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> tallas;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> colores;
    private BigDecimal precioReferencia;
    private UUID productoId;
    private UUID proveedorSugeridoId;
    private String nota;
    private String estado = PENDIENTE;
    private BigDecimal compradaManual;
    private BigDecimal cantidadComprada;
    private BigDecimal costoUnitario;
    private String motivoNoCompra;
    private UUID marcadoPor;
    private OffsetDateTime marcadoEn;
    private String decision;
    private String motivoDecision;
    private UUID decididoPor;
    private OffsetDateTime decididoEn;
    private UUID origenLineaId;
    private UUID raizLineaId;
    private UUID recepcionId;
    private UUID anotadoPor;
    private OffsetDateTime anotadoEn;

    public PedidoLinea() {}

    public UUID getId() { return id; }
    public UUID getPedidoId() { return pedidoId; }
    public void setPedidoId(UUID pedidoId) { this.pedidoId = pedidoId; }
    public Integer getOrden() { return orden; }
    public void setOrden(Integer orden) { this.orden = orden; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public BigDecimal getCantidad() { return cantidad; }
    public void setCantidad(BigDecimal cantidad) { this.cantidad = cantidad; }
    public List<String> getTallas() { return tallas; }
    public void setTallas(List<String> tallas) { this.tallas = tallas; }
    public List<String> getColores() { return colores; }
    public void setColores(List<String> colores) { this.colores = colores; }
    public BigDecimal getPrecioReferencia() { return precioReferencia; }
    public void setPrecioReferencia(BigDecimal precioReferencia) { this.precioReferencia = precioReferencia; }
    public UUID getProductoId() { return productoId; }
    public void setProductoId(UUID productoId) { this.productoId = productoId; }
    public UUID getProveedorSugeridoId() { return proveedorSugeridoId; }
    public void setProveedorSugeridoId(UUID proveedorSugeridoId) { this.proveedorSugeridoId = proveedorSugeridoId; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public BigDecimal getCompradaManual() { return compradaManual; }
    public void setCompradaManual(BigDecimal compradaManual) { this.compradaManual = compradaManual; }
    public BigDecimal getCantidadComprada() { return cantidadComprada; }
    public void setCantidadComprada(BigDecimal cantidadComprada) { this.cantidadComprada = cantidadComprada; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public void setCostoUnitario(BigDecimal costoUnitario) { this.costoUnitario = costoUnitario; }
    public String getMotivoNoCompra() { return motivoNoCompra; }
    public void setMotivoNoCompra(String motivoNoCompra) { this.motivoNoCompra = motivoNoCompra; }
    public UUID getMarcadoPor() { return marcadoPor; }
    public void setMarcadoPor(UUID marcadoPor) { this.marcadoPor = marcadoPor; }
    public OffsetDateTime getMarcadoEn() { return marcadoEn; }
    public void setMarcadoEn(OffsetDateTime marcadoEn) { this.marcadoEn = marcadoEn; }
    public String getDecision() { return decision; }
    public void setDecision(String decision) { this.decision = decision; }
    public String getMotivoDecision() { return motivoDecision; }
    public void setMotivoDecision(String motivoDecision) { this.motivoDecision = motivoDecision; }
    public UUID getDecididoPor() { return decididoPor; }
    public void setDecididoPor(UUID decididoPor) { this.decididoPor = decididoPor; }
    public OffsetDateTime getDecididoEn() { return decididoEn; }
    public void setDecididoEn(OffsetDateTime decididoEn) { this.decididoEn = decididoEn; }
    public UUID getOrigenLineaId() { return origenLineaId; }
    public void setOrigenLineaId(UUID origenLineaId) { this.origenLineaId = origenLineaId; }
    public UUID getRaizLineaId() { return raizLineaId; }
    public void setRaizLineaId(UUID raizLineaId) { this.raizLineaId = raizLineaId; }
    public UUID getRecepcionId() { return recepcionId; }
    public void setRecepcionId(UUID recepcionId) { this.recepcionId = recepcionId; }
    public UUID getAnotadoPor() { return anotadoPor; }
    public void setAnotadoPor(UUID anotadoPor) { this.anotadoPor = anotadoPor; }
    public OffsetDateTime getAnotadoEn() { return anotadoEn; }
    public void setAnotadoEn(OffsetDateTime anotadoEn) { this.anotadoEn = anotadoEn; }
}
