package pe.gestion.reportes.datos;

import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import pe.gestion.compartido.persistencia.EntidadAuditada;
import pe.gestion.reportes.consulta.Definicion;

/** Un reporte personalizado de la empresa: su fuente y su diseño. */
@Entity
@Table(name = "reporte")
public class Reporte extends EntidadAuditada {

    @Id
    private UUID id;
    private String nombre;
    private String descripcion;
    private String fuente;
    @JdbcTypeCode(SqlTypes.JSON)
    private Definicion definicion;

    protected Reporte() {}

    public Reporte(String nombre, String descripcion, String fuente, Definicion definicion) {
        this.id = UUID.randomUUID();
        cambiar(nombre, descripcion, fuente, definicion);
    }

    public void cambiar(String nombre, String descripcion, String fuente, Definicion definicion) {
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.fuente = fuente;
        this.definicion = definicion;
    }

    public UUID getId() { return id; }
    public String getNombre() { return nombre; }
    public String getDescripcion() { return descripcion; }
    public String getFuente() { return fuente; }
    public Definicion getDefinicion() { return definicion; }
}
