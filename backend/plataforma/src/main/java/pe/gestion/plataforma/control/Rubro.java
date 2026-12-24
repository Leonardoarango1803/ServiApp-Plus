package pe.gestion.plataforma.control;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "rubro", schema = "plataforma")
public class Rubro {

    @Id
    private String codigo;
    private String nombre;

    protected Rubro() {}

    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
}
