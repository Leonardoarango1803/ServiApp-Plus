package pe.gestion.almacenes.datos;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "nivel_ubicacion")
public class NivelUbicacion {

    @Id
    private Integer nivel;
    private String nombre;

    protected NivelUbicacion() {}

    public NivelUbicacion(int nivel, String nombre) {
        this.nivel = nivel;
        this.nombre = nombre;
    }

    public Integer getNivel() { return nivel; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
}
