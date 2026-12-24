package pe.gestion.plataforma.datos;

import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "lista_valor_item")
public class ListaValorItem extends EntidadAuditada {

    public static final String GLOBAL = "GLOBAL";
    public static final String EMPRESA = "EMPRESA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String lista;
    private String codigo;
    private String nombre;
    private int orden;
    private boolean activo = true;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> atributos;
    private String origen;

    protected ListaValorItem() {}

    public ListaValorItem(String lista, String codigo, String nombre, int orden, Map<String, Object> atributos,
                          String origen) {
        this.lista = lista;
        this.codigo = codigo;
        this.nombre = nombre;
        this.orden = orden;
        this.atributos = atributos;
        this.origen = origen;
    }

    public UUID getId() { return id; }
    public String getLista() { return lista; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public int getOrden() { return orden; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public Map<String, Object> getAtributos() { return atributos; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public void setOrden(int orden) { this.orden = orden; }
    public void setAtributos(Map<String, Object> atributos) { this.atributos = atributos; }
    public String getOrigen() { return origen; }
}
