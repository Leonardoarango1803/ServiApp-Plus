package pe.gestion.compras.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Deuda con un proveedor: saldo a crédito de una compra o deuda inicial. */
@Entity
@Table(name = "documento_pagar")
public class DocumentoPagar extends EntidadAuditada {
    public static final String PENDIENTE = "PENDIENTE";
    public static final String PAGADO = "PAGADO";
    public static final String ANULADO = "ANULADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private UUID proveedorId;
    private UUID compraId;
    private LocalDate emision;
    private LocalDate vencimiento;
    private BigDecimal monto;
    private BigDecimal saldo;
    private String estado = PENDIENTE;
    private String nota;

    public DocumentoPagar() {}

    public boolean pendiente() { return PENDIENTE.equals(estado); }
    public boolean vigente() { return !ANULADO.equals(estado); }

    /** Suma (o resta, con monto negativo) al saldo y actualiza el estado. */
    public void ajustarSaldo(BigDecimal delta) {
        this.saldo = this.saldo.add(delta);
        this.estado = saldo.signum() == 0 ? PAGADO : PENDIENTE;
    }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public UUID getProveedorId() { return proveedorId; }
    public void setProveedorId(UUID proveedorId) { this.proveedorId = proveedorId; }
    public UUID getCompraId() { return compraId; }
    public void setCompraId(UUID compraId) { this.compraId = compraId; }
    public LocalDate getEmision() { return emision; }
    public void setEmision(LocalDate emision) { this.emision = emision; }
    public LocalDate getVencimiento() { return vencimiento; }
    public void setVencimiento(LocalDate vencimiento) { this.vencimiento = vencimiento; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public BigDecimal getSaldo() { return saldo; }
    public void setSaldo(BigDecimal saldo) { this.saldo = saldo; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
}
