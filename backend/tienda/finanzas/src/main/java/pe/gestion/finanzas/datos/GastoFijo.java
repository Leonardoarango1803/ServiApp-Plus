package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Gasto recurrente programado: FIJO (mismo monto cada período) o RECIBO (estimado que se reemplaza por el recibo real). */
@Entity
@Table(name = "gasto_fijo")
public class GastoFijo extends EntidadAuditada {
    public static final String FIJO = "FIJO";
    public static final String RECIBO = "RECIBO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String nombre;
    private String categoria;
    private String frecuencia;
    private int meses;
    private int dia;
    private LocalDate mesInicio;
    private LocalDate mesFin;
    private UUID sedeId;
    private UUID proveedorId;
    private String proveedor;
    private String suministro;
    private String forma;
    private BigDecimal monto;
    private BigDecimal estimado;
    private boolean activo = true;
    private String nota;

    public GastoFijo() {}

    public boolean porRecibo() { return RECIBO.equals(forma); }

    public UUID getId() { return id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getCategoria() { return categoria; }
    public void setCategoria(String categoria) { this.categoria = categoria; }
    public String getFrecuencia() { return frecuencia; }
    public void setFrecuencia(String frecuencia) { this.frecuencia = frecuencia; }
    public int getMeses() { return meses; }
    public void setMeses(int meses) { this.meses = meses; }
    public int getDia() { return dia; }
    public void setDia(int dia) { this.dia = dia; }
    public LocalDate getMesInicio() { return mesInicio; }
    public void setMesInicio(LocalDate mesInicio) { this.mesInicio = mesInicio; }
    public LocalDate getMesFin() { return mesFin; }
    public void setMesFin(LocalDate mesFin) { this.mesFin = mesFin; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public UUID getProveedorId() { return proveedorId; }
    public void setProveedorId(UUID proveedorId) { this.proveedorId = proveedorId; }
    public String getProveedor() { return proveedor; }
    public void setProveedor(String proveedor) { this.proveedor = proveedor; }
    public String getSuministro() { return suministro; }
    public void setSuministro(String suministro) { this.suministro = suministro; }
    public String getForma() { return forma; }
    public void setForma(String forma) { this.forma = forma; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public BigDecimal getEstimado() { return estimado; }
    public void setEstimado(BigDecimal estimado) { this.estimado = estimado; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
}
