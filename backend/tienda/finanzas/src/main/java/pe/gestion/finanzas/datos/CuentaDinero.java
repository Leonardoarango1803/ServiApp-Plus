package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Cuenta de dinero fuera de la caja: banco, billetera (Yape, Plin), POS de tarjetas u otra. Solo soles. */
@Entity
@Table(name = "cuenta_dinero")
public class CuentaDinero extends EntidadAuditada {
    public static final String BANCO = "BANCO";
    public static final String BILLETERA = "BILLETERA";
    public static final String TARJETA = "TARJETA";
    public static final String OTRA = "OTRA";
    public static final Set<String> TIPOS = Set.of(BANCO, BILLETERA, TARJETA, OTRA);

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String nombre;
    private String tipo;
    private String entidad;
    private String numero;
    private UUID sedeId;
    private BigDecimal saldo = BigDecimal.ZERO;
    private BigDecimal porLiquidar = BigDecimal.ZERO;
    private BigDecimal comision;
    private Integer diasAbono;
    private UUID cuentaAbonoId;
    private boolean activo = true;

    protected CuentaDinero() {}

    public CuentaDinero(String tipo) {
        this.tipo = tipo;
    }

    public boolean esTarjeta() { return TARJETA.equals(tipo); }

    public void sumarSaldo(BigDecimal monto) { saldo = saldo.add(monto); }

    public void sumarPorLiquidar(BigDecimal monto) { porLiquidar = porLiquidar.add(monto); }

    public UUID getId() { return id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getTipo() { return tipo; }
    public String getEntidad() { return entidad; }
    public void setEntidad(String entidad) { this.entidad = entidad; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public BigDecimal getSaldo() { return saldo; }
    public BigDecimal getPorLiquidar() { return porLiquidar; }
    public BigDecimal getComision() { return comision; }
    public void setComision(BigDecimal comision) { this.comision = comision; }
    public Integer getDiasAbono() { return diasAbono; }
    public void setDiasAbono(Integer diasAbono) { this.diasAbono = diasAbono; }
    public UUID getCuentaAbonoId() { return cuentaAbonoId; }
    public void setCuentaAbonoId(UUID cuentaAbonoId) { this.cuentaAbonoId = cuentaAbonoId; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
}
