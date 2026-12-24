package pe.gestion.caja.datos;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Punto de cobro de una sede. */
@Entity
@Table(name = "caja")
public class Caja extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private String codigo;
    private String nombre;
    private boolean activo = true;

    protected Caja() {}

    public Caja(UUID sedeId, String codigo, String nombre) {
        this.sedeId = sedeId;
        this.codigo = codigo;
        this.nombre = nombre;
    }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
