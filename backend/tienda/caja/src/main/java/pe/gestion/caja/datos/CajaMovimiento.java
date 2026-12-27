package pe.gestion.caja.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Movimiento de una sesión de caja. Solo se insertan filas. */
@Entity
@Table(name = "caja_movimiento")
public class CajaMovimiento {

    public static final String INGRESO = "INGRESO";
    public static final String EGRESO = "EGRESO";

    public static final String MANUAL = "MANUAL";
    public static final String SEPARACION = "SEPARACION";
    public static final String GUARDADO_CIERRE = "GUARDADO_CIERRE";
    /** Dinero que pasa del fondo de guardado a la sesión (cambio proteger-arqueo-y-fondo). */
    public static final String PASE_FONDO = "PASE_FONDO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sesionId;
    private String tipo;
    private String origen;
    private String categoria;
    private String naturaleza;
    private String medioPago;
    private boolean efectivo;
    private BigDecimal monto;
    private UUID referenciaId;
    private UUID empleadoId;
    private String motivo;
    private UUID usuarioId;
    private OffsetDateTime fechaHora;
    private boolean reversion;
    private String proveedor;
    private UUID proveedorId;
    private UUID cuentaId;

    protected CajaMovimiento() {}

    public CajaMovimiento(UUID sesionId, String tipo, String origen, String categoria, String naturaleza,
                          String medioPago, boolean efectivo, BigDecimal monto, UUID referenciaId, UUID empleadoId,
                          String motivo, UUID usuarioId) {
        this.sesionId = sesionId;
        this.tipo = tipo;
        this.origen = origen;
        this.categoria = categoria;
        this.naturaleza = naturaleza;
        this.medioPago = medioPago;
        this.efectivo = efectivo;
        this.monto = monto;
        this.referenciaId = referenciaId;
        this.empleadoId = empleadoId;
        this.motivo = motivo;
        this.usuarioId = usuarioId;
        this.fechaHora = OffsetDateTime.now();
    }

    public boolean ingreso() { return INGRESO.equals(tipo); }

    /** Monto con signo: positivo si entra a la caja, negativo si sale. */
    public boolean isReversion() { return reversion; }
    public void setReversion(boolean reversion) { this.reversion = reversion; }

    public BigDecimal neto() { return ingreso() ? monto : monto.negate(); }

    public UUID getId() { return id; }
    public UUID getSesionId() { return sesionId; }
    public String getTipo() { return tipo; }
    public String getOrigen() { return origen; }
    public String getCategoria() { return categoria; }
    public String getNaturaleza() { return naturaleza; }
    public String getMedioPago() { return medioPago; }
    public boolean isEfectivo() { return efectivo; }
    public BigDecimal getMonto() { return monto; }
    public UUID getReferenciaId() { return referenciaId; }
    public UUID getEmpleadoId() { return empleadoId; }
    public String getMotivo() { return motivo; }
    public UUID getUsuarioId() { return usuarioId; }
    public OffsetDateTime getFechaHora() { return fechaHora; }
    public String getProveedor() { return proveedor; }
    public UUID getProveedorId() { return proveedorId; }

    public UUID getCuentaId() { return cuentaId; }
    public void setCuentaId(UUID cuentaId) { this.cuentaId = cuentaId; }

    public void proveedor(UUID proveedorId, String proveedor) {
        this.proveedorId = proveedorId;
        this.proveedor = proveedor;
    }
}
