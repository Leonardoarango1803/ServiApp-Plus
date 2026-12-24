package pe.gestion.auth.datos;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "rol")
public class Rol extends EntidadAuditada {

    public static final String ADMINISTRADOR = "Administrador";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String nombre;
    private String descripcion;
    private boolean sistema;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "rol_permiso", joinColumns = @JoinColumn(name = "rol_id"))
    @Column(name = "permiso")
    private Set<String> permisos = new HashSet<>();

    protected Rol() {}

    public Rol(String nombre, String descripcion, boolean sistema) {
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.sistema = sistema;
    }

    public UUID getId() { return id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public boolean isSistema() { return sistema; }
    public Set<String> getPermisos() { return permisos; }

    public void reemplazarPermisos(Set<String> nuevos) {
        permisos.clear();
        permisos.addAll(nuevos);
    }
}
