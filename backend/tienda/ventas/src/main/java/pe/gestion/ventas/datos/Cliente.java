package pe.gestion.ventas.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "cliente")
public class Cliente extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String tipoDocumento;
    private String numeroDocumento;
    private String nombre;
    private String telefono;
    private BigDecimal saldo = BigDecimal.ZERO;
    private boolean activo = true;
    private BigDecimal limiteCredito;

    protected Cliente() {}

    public Cliente(String tipoDocumento, String numeroDocumento, String nombre, String telefono) {
        this.tipoDocumento = tipoDocumento;
        this.numeroDocumento = numeroDocumento;
        this.nombre = nombre;
        this.telefono = telefono;
    }

    public UUID getId() { return id; }
    public String getTipoDocumento() { return tipoDocumento; }
    public String getNumeroDocumento() { return numeroDocumento; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public BigDecimal getSaldo() { return saldo; }
    public void sumarSaldo(BigDecimal monto) { this.saldo = this.saldo.add(monto); }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public BigDecimal getLimiteCredito() { return limiteCredito; }
    public void setLimiteCredito(BigDecimal limiteCredito) { this.limiteCredito = limiteCredito; }
    public void setSaldo(BigDecimal saldo) { this.saldo = saldo; }
}
