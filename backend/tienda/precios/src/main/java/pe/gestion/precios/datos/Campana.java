package pe.gestion.precios.datos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/**
 * Campaña de una fecha especial: vigencia, canales, banner y productos o modelos destacados. Sus promociones y cupones
 * la referencian. El estado PROGRAMADA, ACTIVA o FINALIZADA se deriva de las fechas, salvo BORRADOR o CANCELADA.
 */
@Entity
@Table(name = "campana")
public class Campana extends EntidadAuditada {

    public static final String BORRADOR = "BORRADOR";
    public static final String PROGRAMADA = "PROGRAMADA";
    public static final String ACTIVA = "ACTIVA";
    public static final String FINALIZADA = "FINALIZADA";
    public static final String CANCELADA = "CANCELADA";

    /** Producto o modelo destacado, en el orden de la lista. */
    @Embeddable
    public static class Destacado {
        private UUID productoId;
        private UUID modeloId;

        protected Destacado() {}

        public Destacado(UUID productoId, UUID modeloId) {
            this.productoId = productoId;
            this.modeloId = modeloId;
        }

        public UUID getProductoId() { return productoId; }
        public UUID getModeloId() { return modeloId; }
    }

    @Id
    @jakarta.persistence.GeneratedValue(strategy = jakarta.persistence.GenerationType.UUID)
    private UUID id;
    private String codigo;
    private String codigoNormalizado;
    private String nombre;
    private String descripcion;
    private LocalDate desde;
    private LocalDate hasta;
    private String estadoManual;
    private String bannerRuta;
    private String bannerTipo;
    private String bannerSha256;
    private OffsetDateTime canceladaEn;
    private UUID canceladaPor;

    /** Vacío = todos los canales. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "campana_canal", joinColumns = @JoinColumn(name = "campana_id"))
    @Column(name = "canal")
    private Set<String> canales = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "campana_destacado", joinColumns = @JoinColumn(name = "campana_id"))
    @OrderColumn(name = "orden")
    private List<Destacado> destacados = new ArrayList<>();

    public Campana() {}

    public static String normalizar(String codigo) {
        return codigo == null ? null : codigo.trim().toUpperCase(java.util.Locale.ROOT);
    }

    /** Estado a la fecha indicada (de Lima). */
    public String estado(LocalDate hoy) {
        if (estadoManual != null) return estadoManual;
        if (hoy.isBefore(desde)) return PROGRAMADA;
        return hoy.isAfter(hasta) ? FINALIZADA : ACTIVA;
    }

    /** La campaña cubre la fecha: no está cancelada y la fecha cae en su vigencia. */
    public boolean cubre(LocalDate fecha) {
        return !CANCELADA.equals(estadoManual) && !fecha.isBefore(desde) && !fecha.isAfter(hasta);
    }

    public void cancelar(UUID usuario) {
        estadoManual = CANCELADA;
        canceladaEn = OffsetDateTime.now();
        canceladaPor = usuario;
    }

    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) {
        this.codigo = codigo.trim();
        this.codigoNormalizado = normalizar(codigo);
    }
    public String getCodigoNormalizado() { return codigoNormalizado; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public LocalDate getDesde() { return desde; }
    public void setDesde(LocalDate desde) { this.desde = desde; }
    public LocalDate getHasta() { return hasta; }
    public void setHasta(LocalDate hasta) { this.hasta = hasta; }
    public String getEstadoManual() { return estadoManual; }
    public void setEstadoManual(String estadoManual) { this.estadoManual = estadoManual; }
    public String getBannerRuta() { return bannerRuta; }
    public String getBannerTipo() { return bannerTipo; }
    public String getBannerSha256() { return bannerSha256; }
    public void setBanner(String ruta, String tipo, String sha256) {
        this.bannerRuta = ruta;
        this.bannerTipo = tipo;
        this.bannerSha256 = sha256;
    }
    public OffsetDateTime getCanceladaEn() { return canceladaEn; }
    public UUID getCanceladaPor() { return canceladaPor; }
    public Set<String> getCanales() { return canales; }
    public List<Destacado> getDestacados() { return destacados; }
}
