package pe.gestion.almacenes.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "ubicacion")
public class Ubicacion extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID almacenId;
    private UUID padreId;
    private int nivel;
    private String codigo;
    private String nombre;
    private String codigoCompleto;
    @Column(name = "pos_x")
    private BigDecimal posX;
    @Column(name = "pos_y")
    private BigDecimal posY;
    @Column(name = "pos_z")
    private BigDecimal posZ;
    private BigDecimal ancho;
    private BigDecimal alto;
    private BigDecimal profundidad;
    private BigDecimal giro = BigDecimal.ZERO;
    private boolean activo = true;

    protected Ubicacion() {}

    public Ubicacion(UUID almacenId, UUID padreId, int nivel, String codigo, String nombre, String codigoCompleto) {
        this.almacenId = almacenId;
        this.padreId = padreId;
        this.nivel = nivel;
        this.codigo = codigo;
        this.nombre = nombre;
        this.codigoCompleto = codigoCompleto;
    }

    public void espacio(BigDecimal x, BigDecimal y, BigDecimal z, BigDecimal ancho, BigDecimal alto,
                        BigDecimal profundidad, BigDecimal giro) {
        this.posX = x;
        this.posY = y;
        this.posZ = z;
        this.ancho = ancho;
        this.alto = alto;
        this.profundidad = profundidad;
        this.giro = giro == null ? BigDecimal.ZERO : giro;
    }

    public UUID getId() { return id; }
    public UUID getAlmacenId() { return almacenId; }
    public UUID getPadreId() { return padreId; }
    public int getNivel() { return nivel; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getCodigoCompleto() { return codigoCompleto; }
    public BigDecimal getPosX() { return posX; }
    public BigDecimal getPosY() { return posY; }
    public BigDecimal getPosZ() { return posZ; }
    public BigDecimal getAncho() { return ancho; }
    public BigDecimal getAlto() { return alto; }
    public BigDecimal getProfundidad() { return profundidad; }
    public BigDecimal getGiro() { return giro; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
