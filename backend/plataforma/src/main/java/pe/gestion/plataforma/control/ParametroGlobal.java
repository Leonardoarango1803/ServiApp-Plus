package pe.gestion.plataforma.control;

import java.math.BigDecimal;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "parametro_global", schema = "plataforma")
public class ParametroGlobal {

    @Id
    private String codigo;
    private String tipoDato;
    private String valor;
    private boolean protegido;
    private String descripcion;
    /** Valor mínimo permitido de un parámetro numérico; nulo si no tiene. */
    private BigDecimal minimo;
    /** Valor máximo permitido de un parámetro numérico; nulo si no tiene. */
    private BigDecimal maximo;

    protected ParametroGlobal() {}

    public ParametroGlobal(String codigo, String tipoDato, String valor, boolean protegido, String descripcion) {
        this.codigo = codigo;
        this.tipoDato = tipoDato;
        this.valor = valor;
        this.protegido = protegido;
        this.descripcion = descripcion;
    }

    public String getCodigo() { return codigo; }
    public String getTipoDato() { return tipoDato; }
    public String getValor() { return valor; }
    public void setValor(String valor) { this.valor = valor; }
    public boolean isProtegido() { return protegido; }
    public String getDescripcion() { return descripcion; }
    public BigDecimal getMinimo() { return minimo; }
    public BigDecimal getMaximo() { return maximo; }
}
