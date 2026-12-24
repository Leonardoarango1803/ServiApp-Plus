package pe.gestion.almacenes.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "almacen")
public class Almacen extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String codigo;
    private String nombre;
    private String tipo;
    private UUID sedeId;
    private String direccion;
    private boolean activo = true;
    private BigDecimal ancho;
    private BigDecimal alto;
    private BigDecimal profundidad;

    protected Almacen() {}

    public Almacen(String codigo, String nombre, String tipo, UUID sedeId, String direccion) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.tipo = tipo;
        this.sedeId = sedeId;
        this.direccion = direccion;
    }

    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public String getDireccion() { return direccion; }
    public void setDireccion(String direccion) { this.direccion = direccion; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public BigDecimal getAncho() { return ancho; }
    public BigDecimal getAlto() { return alto; }
    public BigDecimal getProfundidad() { return profundidad; }

    public void medidas(BigDecimal ancho, BigDecimal alto, BigDecimal profundidad) {
        this.ancho = ancho;
        this.alto = alto;
        this.profundidad = profundidad;
    }
}
