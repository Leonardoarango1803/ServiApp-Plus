package pe.gestion.catalogo.datos;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Atributo que distingue las variantes de un modelo, como TALLA o COLOR. */
@Entity
@Table(name = "atributo")
public class Atributo extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String codigo;
    private String nombre;
    private int orden;

    protected Atributo() {}

    public Atributo(String codigo, String nombre, int orden) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.orden = orden;
    }

    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public int getOrden() { return orden; }
    public void setOrden(int orden) { this.orden = orden; }
}
