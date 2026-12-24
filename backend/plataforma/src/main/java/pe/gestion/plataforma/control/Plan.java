package pe.gestion.plataforma.control;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "plan", schema = "plataforma")
public class Plan {

    @Id
    private UUID id;
    private String codigo;
    private String nombre;
    private BigDecimal precio;
    private BigDecimal precioAnual;
    private Integer duracionDias;
    private boolean esPrueba;
    private boolean activo = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "plan_modulo", schema = "plataforma", joinColumns = @JoinColumn(name = "plan_id"))
    @Column(name = "modulo")
    private Set<String> modulos = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "plan_limite", schema = "plataforma", joinColumns = @JoinColumn(name = "plan_id"))
    @MapKeyColumn(name = "recurso")
    @Column(name = "maximo")
    private Map<String, Integer> limites = new HashMap<>();

    protected Plan() {}

    public Plan(String codigo, String nombre, BigDecimal precio, Integer duracionDias, boolean esPrueba) {
        this.id = UUID.randomUUID();
        this.codigo = codigo;
        this.nombre = nombre;
        this.precio = precio;
        this.duracionDias = duracionDias;
        this.esPrueba = esPrueba;
    }

    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public BigDecimal getPrecio() { return precio; }
    public Integer getDuracionDias() { return duracionDias; }
    public boolean isEsPrueba() { return esPrueba; }
    public boolean isActivo() { return activo; }
    public Set<String> getModulos() { return modulos; }
    public Map<String, Integer> getLimites() { return limites; }
    public BigDecimal getPrecioAnual() { return precioAnual; }
    public void setPrecioAnual(BigDecimal precioAnual) { this.precioAnual = precioAnual; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public void setPrecio(BigDecimal precio) { this.precio = precio; }
    public void setActivo(boolean activo) { this.activo = activo; }

    /** Precio de un ciclo; nulo si el plan no ofrece ese ciclo. */
    public BigDecimal precioDe(String ciclo) {
        return "ANUAL".equals(ciclo) ? precioAnual : precio;
    }
}
