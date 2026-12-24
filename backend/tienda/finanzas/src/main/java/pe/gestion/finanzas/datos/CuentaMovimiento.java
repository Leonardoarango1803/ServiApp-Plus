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

/** Movimiento de una cuenta de dinero. Las reversiones apuntan al movimiento que deshacen. */
@Entity
@Table(name = "cuenta_movimiento")
public class CuentaMovimiento {
    public static final String INGRESO = "INGRESO";
    public static final String EGRESO = "EGRESO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID cuentaId;
    private LocalDate fecha;
    private String tipo;
    private BigDecimal monto;
    private String naturaleza;
    private String categoria;
    private String origen;
    private UUID referenciaId;
    private String referencia;
    private String medioPago;
    private UUID proveedorId;
    private String proveedor;
    private UUID liquidacionId;
    private UUID revierteId;
    private boolean revertido;
    private String motivo;
    private UUID usuarioId;
    private OffsetDateTime registradoEn = OffsetDateTime.now();

    protected CuentaMovimiento() {}

    public CuentaMovimiento(UUID cuentaId, LocalDate fecha, String tipo, BigDecimal monto, String naturaleza,
                            String categoria, String origen, UUID referenciaId, String motivo, UUID usuarioId) {
        this.cuentaId = cuentaId;
        this.fecha = fecha;
        this.tipo = tipo;
        this.monto = monto;
        this.naturaleza = naturaleza;
        this.categoria = categoria;
        this.origen = origen;
        this.referenciaId = referenciaId;
        this.motivo = motivo;
        this.usuarioId = usuarioId;
    }

    public boolean ingreso() { return INGRESO.equals(tipo); }

    public boolean esReversion() { return revierteId != null; }

    public BigDecimal neto() { return ingreso() ? monto : monto.negate(); }

    public UUID getId() { return id; }
    public UUID getCuentaId() { return cuentaId; }
    public LocalDate getFecha() { return fecha; }
    public String getTipo() { return tipo; }
    public BigDecimal getMonto() { return monto; }
    public String getNaturaleza() { return naturaleza; }
    public String getCategoria() { return categoria; }
    public String getOrigen() { return origen; }
    public UUID getReferenciaId() { return referenciaId; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }
    public String getMedioPago() { return medioPago; }
    public void setMedioPago(String medioPago) { this.medioPago = medioPago; }
    public UUID getProveedorId() { return proveedorId; }
    public String getProveedor() { return proveedor; }
    public void proveedor(UUID proveedorId, String proveedor) {
        this.proveedorId = proveedorId;
        this.proveedor = proveedor;
    }
    public UUID getLiquidacionId() { return liquidacionId; }
    public void setLiquidacionId(UUID liquidacionId) { this.liquidacionId = liquidacionId; }
    public UUID getRevierteId() { return revierteId; }
    public void setRevierteId(UUID revierteId) { this.revierteId = revierteId; }
    public boolean isRevertido() { return revertido; }
    public void setRevertido(boolean revertido) { this.revertido = revertido; }
    public String getMotivo() { return motivo; }
    public UUID getUsuarioId() { return usuarioId; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
}
