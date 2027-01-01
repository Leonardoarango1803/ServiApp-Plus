package pe.gestion.catalogo.datos;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Guarda solo lo que cambió: editar la ficha no pisa el precio o el costo que otra persona puso a la vez. */
@Entity
@DynamicUpdate
@Table(name = "producto")
public class Producto extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String codigo;
    private String nombre;
    private String descripcion;
    private UUID categoriaId;
    private String unidad;
    /** GRAVADO, EXONERADO o INAFECTO (ver {@code CatalogoApi}). */
    private String afectacionIgv = "GRAVADO";
    private BigDecimal costo = BigDecimal.ZERO;
    private BigDecimal precio = BigDecimal.ZERO;
    /** Espera precio: el guardado es 0 y no se vende. Fijar cualquier precio, incluido 0, quita la marca. */
    private boolean sinPrecio;
    private BigDecimal stockMinimo = BigDecimal.ZERO;
    private String rubro;
    private boolean activo = true;
    private UUID modeloId;
    private boolean precioPropio;
    private String combinacion;

    @Column(insertable = false, updatable = false)
    private String busqueda;

    /** Valores de atributo de una variante: atributo → valor. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "producto_atributo", joinColumns = @JoinColumn(name = "producto_id"))
    @MapKeyColumn(name = "atributo_id")
    @Column(name = "valor_id")
    @BatchSize(size = 100)
    private Map<UUID, UUID> valores = new LinkedHashMap<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "producto_codigo_barras", joinColumns = @JoinColumn(name = "producto_id"))
    @Column(name = "codigo")
    @BatchSize(size = 100)
    private Set<String> codigosBarras = new LinkedHashSet<>();

    protected Producto() {}

    public Producto(String codigo) {
        this.codigo = codigo;
    }

    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public UUID getCategoriaId() { return categoriaId; }
    public void setCategoriaId(UUID categoriaId) { this.categoriaId = categoriaId; }
    public String getUnidad() { return unidad; }
    public void setUnidad(String unidad) { this.unidad = unidad; }
    public String getAfectacionIgv() { return afectacionIgv; }
    public void setAfectacionIgv(String afectacionIgv) { this.afectacionIgv = afectacionIgv; }
    public BigDecimal getCosto() { return costo; }
    public void setCosto(BigDecimal costo) { this.costo = costo; }
    public BigDecimal getPrecio() { return precio; }
    /** Fija el precio: el producto deja de estar sin precio. */
    public void setPrecio(BigDecimal precio) {
        this.precio = precio;
        this.sinPrecio = false;
    }
    public boolean isSinPrecio() { return sinPrecio; }
    /** Marca un producto nuevo como sin precio; uno con precio no vuelve a este estado. */
    public void crearSinPrecio() {
        this.precio = BigDecimal.ZERO;
        this.sinPrecio = true;
    }
    /** El precio, o nulo si el producto está sin precio. */
    public BigDecimal precioPuesto() { return sinPrecio ? null : precio; }
    public BigDecimal getStockMinimo() { return stockMinimo; }
    public void setStockMinimo(BigDecimal stockMinimo) { this.stockMinimo = stockMinimo; }
    public String getRubro() { return rubro; }
    public void setRubro(String rubro) { this.rubro = rubro; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public Set<String> getCodigosBarras() { return codigosBarras; }
    public UUID getModeloId() { return modeloId; }
    public void setModeloId(UUID modeloId) { this.modeloId = modeloId; }
    public boolean isPrecioPropio() { return precioPropio; }
    public void setPrecioPropio(boolean precioPropio) { this.precioPropio = precioPropio; }
    public String getCombinacion() { return combinacion; }
    public void setCombinacion(String combinacion) { this.combinacion = combinacion; }
    public Map<UUID, UUID> getValores() { return valores; }
}
