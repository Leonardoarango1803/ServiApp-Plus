package pe.gestion.ventas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Documento por cobrar generado por el monto a cuenta de una venta. */
@Entity
@Table(name = "cuenta_cobrar")
public class CuentaCobrar extends EntidadAuditada {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String PAGADA = "PAGADA";
    public static final String ANULADA = "ANULADA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID clienteId;
    private UUID ventaId;
    private UUID sedeId;
    private LocalDate emision;
    private LocalDate vencimiento;
    private BigDecimal monto;
    private BigDecimal saldo;
    private String estado = PENDIENTE;

    protected CuentaCobrar() {}

    public CuentaCobrar(UUID clienteId, UUID ventaId, UUID sedeId, LocalDate emision, LocalDate vencimiento,
                        BigDecimal monto) {
        this.clienteId = clienteId;
        this.ventaId = ventaId;
        this.sedeId = sedeId;
        this.emision = emision;
        this.vencimiento = vencimiento;
        this.monto = monto;
        this.saldo = monto;
    }

    /** Suma (o resta, con monto negativo) al saldo y actualiza el estado. */
    public void ajustarSaldo(BigDecimal monto) {
        this.saldo = this.saldo.add(monto);
        this.estado = saldo.signum() == 0 ? PAGADA : PENDIENTE;
    }

    /** Baja la deuda del documento por una devolución: su monto y su saldo, sin tocar lo ya cobrado. */
    public void reducir(BigDecimal monto) {
        this.monto = this.monto.subtract(monto);
        ajustarSaldo(monto.negate());
    }

    public void anular() {
        this.estado = ANULADA;
    }

    public boolean pendiente() { return PENDIENTE.equals(estado); }
    public UUID getId() { return id; }
    public UUID getClienteId() { return clienteId; }
    public UUID getVentaId() { return ventaId; }
    public UUID getSedeId() { return sedeId; }
    public LocalDate getEmision() { return emision; }
    public LocalDate getVencimiento() { return vencimiento; }
    public BigDecimal getMonto() { return monto; }
    public BigDecimal getSaldo() { return saldo; }
    public String getEstado() { return estado; }
}
