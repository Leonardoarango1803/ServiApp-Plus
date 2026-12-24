package pe.gestion.plataforma.datos;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "sede")
public class Sede extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String codigo;
    private String nombre;
    private String direccion;
    private String telefono;
    private boolean principal;
    private boolean activo = true;

    protected Sede() {}

    public Sede(String codigo, String nombre, String direccion, boolean principal) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.direccion = direccion;
        this.principal = principal;
    }

    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public String getDireccion() { return direccion; }
    public String getTelefono() { return telefono; }
    public boolean isPrincipal() { return principal; }
    public boolean isActivo() { return activo; }

    public void setNombre(String nombre) { this.nombre = nombre; }
    public void setDireccion(String direccion) { this.direccion = direccion; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public void setPrincipal(boolean principal) { this.principal = principal; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
