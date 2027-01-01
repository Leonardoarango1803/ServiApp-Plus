package pe.gestion.catalogo.datos;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import org.hibernate.annotations.BatchSize;

import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import org.hibernate.annotations.DynamicUpdate;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Modelo de producto que agrupa variantes por atributos (por ejemplo "Polo básico" en tallas y colores). */
@Entity
@DynamicUpdate
@Table(name = "modelo")
public class Modelo extends EntidadAuditada {

    /** Atributo del modelo, en su orden. */
    @Embeddable
    public static class AtributoModelo {
        @Column(name = "atributo_id")
        private UUID atributoId;
        private short orden;

        protected AtributoModelo() {}

        public AtributoModelo(UUID atributoId, short orden) {
            this.atributoId = atributoId;
            this.orden = orden;
        }

        public UUID getAtributoId() { return atributoId; }
        public short getOrden() { return orden; }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String codigo;
    private String nombre;
    private String descripcion;
    private UUID categoriaId;
    private String unidad;
    /** GRAVADO, EXONERADO o INAFECTO: la heredan sus variantes al generarse. */
    private String afectacionIgv = "GRAVADO";
    private BigDecimal costo = BigDecimal.ZERO;
    private BigDecimal precio = BigDecimal.ZERO;
    /** Espera precio: el guardado es 0 y sus variantes se generan sin precio. */
    private boolean sinPrecio;
    private boolean activo = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "modelo_atributo", joinColumns = @JoinColumn(name = "modelo_id"))
    @OrderBy("orden")
    @BatchSize(size = 100)
    private List<AtributoModelo> atributos = new ArrayList<>();

    protected Modelo() {}

    public Modelo(String codigo) {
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
    /** Fija el precio: el modelo deja de estar sin precio. */
    public void setPrecio(BigDecimal precio) {
        this.precio = precio;
        this.sinPrecio = false;
    }
    public boolean isSinPrecio() { return sinPrecio; }
    /** Marca un modelo nuevo como sin precio; uno con precio no vuelve a este estado. */
    public void crearSinPrecio() {
        this.precio = BigDecimal.ZERO;
        this.sinPrecio = true;
    }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public List<AtributoModelo> getAtributos() { return atributos; }

    /** Ids de los atributos en su orden. */
    public List<UUID> atributoIds() {
        return atributos.stream().sorted(java.util.Comparator.comparingInt(AtributoModelo::getOrden))
                .map(AtributoModelo::getAtributoId).toList();
    }
}
