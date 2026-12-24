package pe.gestion.catalogo.datos;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Valor de un atributo, como la talla M o el color Negro. */
@Entity
@Table(name = "atributo_valor")
public class AtributoValor {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID atributoId;
    private String codigo;
    private String nombre;
    private int orden;
    private boolean activo = true;

    protected AtributoValor() {}

    public AtributoValor(UUID atributoId, String codigo, String nombre, int orden) {
        this.atributoId = atributoId;
        this.codigo = codigo;
        this.nombre = nombre;
        this.orden = orden;
    }

    public UUID getId() { return id; }
    public UUID getAtributoId() { return atributoId; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public int getOrden() { return orden; }
    public void setOrden(int orden) { this.orden = orden; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
