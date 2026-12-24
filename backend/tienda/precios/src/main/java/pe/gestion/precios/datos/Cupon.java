package pe.gestion.precios.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Cupón con código: PORCENTAJE (con tope opcional) o MONTO, vigencia, mínimo y límite de usos. */
@Entity
@Table(name = "cupon")
public class Cupon extends EntidadAuditada {

    public static final String PORCENTAJE = "PORCENTAJE";
    public static final String MONTO = "MONTO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String codigo;
    private String codigoNormalizado;
    private String tipo;
    private BigDecimal valor;
    private BigDecimal tope;
    private BigDecimal minimo;
    private Integer limiteUsos;
    private boolean acumulable;
    private LocalDate desde;
    private LocalDate hasta;
    private boolean activo = true;
    private UUID campanaId;

    /** Vacío = todos los canales. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "cupon_canal", joinColumns = @JoinColumn(name = "cupon_id"))
    @Column(name = "canal")
    private Set<String> canales = new LinkedHashSet<>();

    public Cupon() {}

    public static String normalizar(String codigo) {
        return codigo == null ? null : codigo.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) {
        this.codigo = codigo.trim();
        this.codigoNormalizado = normalizar(codigo);
    }
    public String getCodigoNormalizado() { return codigoNormalizado; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public BigDecimal getValor() { return valor; }
    public void setValor(BigDecimal valor) { this.valor = valor; }
    public BigDecimal getTope() { return tope; }
    public void setTope(BigDecimal tope) { this.tope = tope; }
    public BigDecimal getMinimo() { return minimo; }
    public void setMinimo(BigDecimal minimo) { this.minimo = minimo; }
    public Integer getLimiteUsos() { return limiteUsos; }
    public void setLimiteUsos(Integer limiteUsos) { this.limiteUsos = limiteUsos; }
    public boolean isAcumulable() { return acumulable; }
    public void setAcumulable(boolean acumulable) { this.acumulable = acumulable; }
    public LocalDate getDesde() { return desde; }
    public void setDesde(LocalDate desde) { this.desde = desde; }
    public LocalDate getHasta() { return hasta; }
    public void setHasta(LocalDate hasta) { this.hasta = hasta; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public Set<String> getCanales() { return canales; }
    public UUID getCampanaId() { return campanaId; }
    public void setCampanaId(UUID campanaId) { this.campanaId = campanaId; }
}
