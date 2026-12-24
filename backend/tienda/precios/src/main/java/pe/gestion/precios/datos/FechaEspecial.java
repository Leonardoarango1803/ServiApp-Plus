package pe.gestion.precios.datos;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/**
 * Fecha especial del calendario: de la plataforma (sugerida; fija o con una regla móvil) o propia de la empresa
 * (mes y día; con año es única, sin año se repite cada año).
 */
@Entity
@Table(name = "fecha_especial")
public class FechaEspecial extends EntidadAuditada {

    public static final String PLATAFORMA = "PLATAFORMA";
    public static final String EMPRESA = "EMPRESA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String codigo;
    private String nombre;
    private Short mes;
    private Short dia;
    private String regla;
    private Integer anio;
    private String origen = EMPRESA;
    private boolean oculta;

    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public Short getMes() { return mes; }
    public Short getDia() { return dia; }
    public void setFecha(int mes, int dia, Integer anio) {
        this.mes = (short) mes;
        this.dia = (short) dia;
        this.anio = anio;
    }
    public String getRegla() { return regla; }
    public Integer getAnio() { return anio; }
    public String getOrigen() { return origen; }
    public boolean isOculta() { return oculta; }
    public void setOculta(boolean oculta) { this.oculta = oculta; }
}
