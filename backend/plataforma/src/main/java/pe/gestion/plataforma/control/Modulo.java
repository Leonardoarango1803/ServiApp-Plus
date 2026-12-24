package pe.gestion.plataforma.control;

import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "modulo", schema = "plataforma")
public class Modulo {

    @Id
    private String codigo;
    private String nombre;
    private String descripcion;
    private boolean base;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "modulo_dependencia", schema = "plataforma", joinColumns = @JoinColumn(name = "modulo"))
    @Column(name = "depende_de")
    private Set<String> dependencias = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "modulo_permiso", schema = "plataforma", joinColumns = @JoinColumn(name = "modulo"))
    @Column(name = "permiso")
    private Set<String> permisos = new HashSet<>();

    protected Modulo() {}

    public Modulo(String codigo, String nombre, String descripcion, boolean base) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.base = base;
    }

    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public String getDescripcion() { return descripcion; }
    public boolean isBase() { return base; }
    public Set<String> getDependencias() { return dependencias; }
    public Set<String> getPermisos() { return permisos; }
}
