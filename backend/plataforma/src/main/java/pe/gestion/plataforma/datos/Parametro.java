package pe.gestion.plataforma.datos;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Valor de un parámetro a nivel de empresa (sedeId nulo) o de sede. */
@Entity
@Table(name = "parametro")
public class Parametro extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String codigo;
    private UUID sedeId;
    private String tipoDato;
    private String valor;
    private String descripcion;

    protected Parametro() {}

    public Parametro(String codigo, UUID sedeId, String tipoDato, String valor, String descripcion) {
        this.codigo = codigo;
        this.sedeId = sedeId;
        this.tipoDato = tipoDato;
        this.valor = valor;
        this.descripcion = descripcion;
    }

    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public UUID getSedeId() { return sedeId; }
    public String getTipoDato() { return tipoDato; }
    public String getValor() { return valor; }
    public void setValor(String valor) { this.valor = valor; }
    public String getDescripcion() { return descripcion; }
}
