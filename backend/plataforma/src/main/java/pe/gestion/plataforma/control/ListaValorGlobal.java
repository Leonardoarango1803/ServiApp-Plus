package pe.gestion.plataforma.control;

import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Ítem de lista de valores de la plataforma; con rubro solo se copia a empresas de ese rubro. */
@Entity
@Table(name = "lista_valor_global", schema = "plataforma")
public class ListaValorGlobal {

    @Id
    private UUID id;
    private String lista;
    private String codigo;
    private String nombre;
    private int orden;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> atributos;
    private String rubro;

    protected ListaValorGlobal() {}

    public UUID getId() { return id; }
    public String getLista() { return lista; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public int getOrden() { return orden; }
    public Map<String, Object> getAtributos() { return atributos; }
    public String getRubro() { return rubro; }
}
