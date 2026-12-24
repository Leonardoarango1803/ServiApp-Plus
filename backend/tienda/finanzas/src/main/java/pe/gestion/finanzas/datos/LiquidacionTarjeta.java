package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Lo cobrado con tarjeta en un día, pendiente de que el POS lo abone o ya confirmado. */
@Entity
@Table(name = "liquidacion_tarjeta")
public class LiquidacionTarjeta {
    public static final String PENDIENTE = "PENDIENTE";
    public static final String CONFIRMADA = "CONFIRMADA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID cuentaId;
    private LocalDate fechaVenta;
    private BigDecimal bruto = BigDecimal.ZERO;
    private String estado = PENDIENTE;
    private BigDecimal montoRecibido;
    private BigDecimal comision;
    private LocalDate fechaAbono;
    private UUID confirmadoPor;
    private OffsetDateTime confirmadoEn;

    protected LiquidacionTarjeta() {}

    public LiquidacionTarjeta(UUID cuentaId, LocalDate fechaVenta) {
        this.cuentaId = cuentaId;
        this.fechaVenta = fechaVenta;
    }

    public boolean pendiente() { return PENDIENTE.equals(estado); }

    public void sumar(BigDecimal monto) { bruto = bruto.add(monto); }

    public void confirmar(BigDecimal recibido, BigDecimal comision, LocalDate fecha, UUID usuario) {
        this.estado = CONFIRMADA;
        this.montoRecibido = recibido;
        this.comision = comision;
        this.fechaAbono = fecha;
        this.confirmadoPor = usuario;
        this.confirmadoEn = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getCuentaId() { return cuentaId; }
    public LocalDate getFechaVenta() { return fechaVenta; }
    public BigDecimal getBruto() { return bruto; }
    public String getEstado() { return estado; }
    public BigDecimal getMontoRecibido() { return montoRecibido; }
    public BigDecimal getComision() { return comision; }
    public LocalDate getFechaAbono() { return fechaAbono; }
    public UUID getConfirmadoPor() { return confirmadoPor; }
    public OffsetDateTime getConfirmadoEn() { return confirmadoEn; }
}
