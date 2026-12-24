package pe.gestion.precios.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/**
 * Promoción con vigencia: DESCUENTO, NXM, PRECIO_CANTIDAD o PRECIO_OFERTA, para productos, modelos o categorías, con
 * canales, horario, cupo de unidades y máximo por pedido opcionales.
 */
@Entity
@Table(name = "promocion")
public class Promocion extends EntidadAuditada {

    public static final String DESCUENTO = "DESCUENTO";
    public static final String NXM = "NXM";
    public static final String PRECIO_CANTIDAD = "PRECIO_CANTIDAD";
    public static final String PRECIO_OFERTA = "PRECIO_OFERTA";
    public static final String ACTIVA = "ACTIVA";
    public static final String PAUSADA = "PAUSADA";

    /** Escala de un PRECIO_CANTIDAD: desde cuántas unidades rige qué precio por unidad. */
    @Embeddable
    public static class Escala {
        private BigDecimal desdeCantidad;
        private BigDecimal precio;

        protected Escala() {}

        public Escala(BigDecimal desdeCantidad, BigDecimal precio) {
            this.desdeCantidad = desdeCantidad;
            this.precio = precio;
        }

        public BigDecimal getDesdeCantidad() { return desdeCantidad; }
        public BigDecimal getPrecio() { return precio; }

        @Override
        public boolean equals(Object o) {
            return o instanceof Escala e && desdeCantidad != null && e.desdeCantidad != null
                    && desdeCantidad.compareTo(e.desdeCantidad) == 0;
        }

        @Override
        public int hashCode() {
            return Objects.hash(desdeCantidad == null ? null : desdeCantidad.stripTrailingZeros());
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String nombre;
    private String tipo;
    private BigDecimal porcentaje;
    private BigDecimal monto;
    private Integer lleva;
    private Integer paga;
    private LocalDate desde;
    private LocalDate hasta;
    private Short diasSemana;
    private String estado = ACTIVA;
    private BigDecimal precioOferta;
    // Hora de reloj de la empresa: sin la conversión a UTC que Hibernate aplica a TIME (hibernate.jdbc.time_zone).
    @org.hibernate.annotations.JdbcType(org.hibernate.type.descriptor.jdbc.LocalTimeJdbcType.class)
    private LocalTime horaDesde;
    @org.hibernate.annotations.JdbcType(org.hibernate.type.descriptor.jdbc.LocalTimeJdbcType.class)
    private LocalTime horaHasta;
    private BigDecimal cupo;
    private BigDecimal maxPorPedido;
    private UUID campanaId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "promocion_canal", joinColumns = @JoinColumn(name = "promocion_id"))
    @Column(name = "canal")
    private Set<String> canales = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "promocion_producto", joinColumns = @JoinColumn(name = "promocion_id"))
    @Column(name = "producto_id")
    private Set<UUID> productos = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "promocion_categoria", joinColumns = @JoinColumn(name = "promocion_id"))
    @Column(name = "categoria_id")
    private Set<UUID> categorias = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "promocion_modelo", joinColumns = @JoinColumn(name = "promocion_id"))
    @Column(name = "modelo_id")
    private Set<UUID> modelos = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "promocion_sede", joinColumns = @JoinColumn(name = "promocion_id"))
    @Column(name = "sede_id")
    private Set<UUID> sedes = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "promocion_escala", joinColumns = @JoinColumn(name = "promocion_id"))
    private Set<Escala> escalas = new LinkedHashSet<>();

    public Promocion() {}

    public UUID getId() { return id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public BigDecimal getPorcentaje() { return porcentaje; }
    public void setPorcentaje(BigDecimal porcentaje) { this.porcentaje = porcentaje; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public Integer getLleva() { return lleva; }
    public void setLleva(Integer lleva) { this.lleva = lleva; }
    public Integer getPaga() { return paga; }
    public void setPaga(Integer paga) { this.paga = paga; }
    public LocalDate getDesde() { return desde; }
    public void setDesde(LocalDate desde) { this.desde = desde; }
    public LocalDate getHasta() { return hasta; }
    public void setHasta(LocalDate hasta) { this.hasta = hasta; }
    public Short getDiasSemana() { return diasSemana; }
    public void setDiasSemana(Short diasSemana) { this.diasSemana = diasSemana; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public Set<UUID> getProductos() { return productos; }
    public Set<UUID> getCategorias() { return categorias; }
    public Set<UUID> getModelos() { return modelos; }
    public Set<UUID> getSedes() { return sedes; }
    public Set<Escala> getEscalas() { return escalas; }
    public BigDecimal getPrecioOferta() { return precioOferta; }
    public void setPrecioOferta(BigDecimal precioOferta) { this.precioOferta = precioOferta; }
    public LocalTime getHoraDesde() { return horaDesde; }
    public void setHoraDesde(LocalTime horaDesde) { this.horaDesde = horaDesde; }
    public LocalTime getHoraHasta() { return horaHasta; }
    public void setHoraHasta(LocalTime horaHasta) { this.horaHasta = horaHasta; }
    public BigDecimal getCupo() { return cupo; }
    public void setCupo(BigDecimal cupo) { this.cupo = cupo; }
    public BigDecimal getMaxPorPedido() { return maxPorPedido; }
    public void setMaxPorPedido(BigDecimal maxPorPedido) { this.maxPorPedido = maxPorPedido; }
    public Set<String> getCanales() { return canales; }
    public UUID getCampanaId() { return campanaId; }
    public void setCampanaId(UUID campanaId) { this.campanaId = campanaId; }
    public java.time.OffsetDateTime getCreadoEn() { return creadoEn; }
}
