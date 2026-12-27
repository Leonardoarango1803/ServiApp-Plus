package pe.gestion.caja.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Entrada, salida o traspaso del fondo de guardado. Solo se insertan filas. */
@Entity
@Table(name = "fondo_movimiento")
public class FondoMovimiento {

    public static final String ENTRADA = "ENTRADA";
    public static final String SALIDA = "SALIDA";
    public static final String TRASPASO_ENTRADA = "TRASPASO_ENTRADA";
    public static final String TRASPASO_SALIDA = "TRASPASO_SALIDA";

    public static final String SEPARACION = "SEPARACION";
    public static final String GUARDADO_CIERRE = "GUARDADO_CIERRE";
    public static final String MANUAL = "MANUAL";
    public static final String TRASPASO = "TRASPASO";
    /** Dinero que sale del fondo hacia una sesión de caja (cambio proteger-arqueo-y-fondo). */
    public static final String PASE_CAJA = "PASE_CAJA";

    /** Datos descriptivos opcionales del movimiento. */
    public record Detalle(String responsable, String banco, String numeroOperacion, String proveedor, String motivo,
                          UUID sesionId, UUID traspasoId) {
        public static Detalle de(String motivo) {
            return new Detalle(null, null, null, null, motivo, null, null);
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private UUID apartadoId;
    private String tipo;
    private String origen;
    private String categoria;
    private String naturaleza;
    private BigDecimal monto;
    private LocalDate fecha;
    private String responsable;
    private String banco;
    private String numeroOperacion;
    private String proveedor;
    private UUID proveedorId;
    private String motivo;
    private UUID sesionId;
    private UUID traspasoId;
    private UUID usuarioId;
    private OffsetDateTime registradoEn;
    private boolean reversion;
    private UUID referenciaId;
    private UUID cuentaId;

    protected FondoMovimiento() {}

    public FondoMovimiento(UUID sedeId, UUID apartadoId, String tipo, String origen, String categoria,
                           String naturaleza, BigDecimal monto, LocalDate fecha, Detalle d, UUID usuarioId) {
        this.sedeId = sedeId;
        this.apartadoId = apartadoId;
        this.tipo = tipo;
        this.origen = origen;
        this.categoria = categoria;
        this.naturaleza = naturaleza;
        this.monto = monto;
        this.fecha = fecha;
        this.responsable = d.responsable();
        this.banco = d.banco();
        this.numeroOperacion = d.numeroOperacion();
        this.proveedor = d.proveedor();
        this.motivo = d.motivo();
        this.sesionId = d.sesionId();
        this.traspasoId = d.traspasoId();
        this.usuarioId = usuarioId;
        this.registradoEn = OffsetDateTime.now();
    }

    public boolean isReversion() { return reversion; }
    public UUID getReferenciaId() { return referenciaId; }
    public UUID getCuentaId() { return cuentaId; }
    public void setCuentaId(UUID cuentaId) { this.cuentaId = cuentaId; }

    /** Marca el movimiento con la operación de otro módulo que lo originó y si revierte una salida anterior. */
    public void referencia(UUID referenciaId, boolean reversion) {
        this.referenciaId = referenciaId;
        this.reversion = reversion;
    }

    public boolean entra() { return ENTRADA.equals(tipo) || TRASPASO_ENTRADA.equals(tipo); }

    public BigDecimal neto() { return entra() ? monto : monto.negate(); }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public UUID getApartadoId() { return apartadoId; }
    public String getTipo() { return tipo; }
    public String getOrigen() { return origen; }
    public String getCategoria() { return categoria; }
    public String getNaturaleza() { return naturaleza; }
    public BigDecimal getMonto() { return monto; }
    public LocalDate getFecha() { return fecha; }
    public String getResponsable() { return responsable; }
    public String getBanco() { return banco; }
    public String getNumeroOperacion() { return numeroOperacion; }
    public String getProveedor() { return proveedor; }
    public UUID getProveedorId() { return proveedorId; }
    public void setProveedorId(UUID proveedorId) { this.proveedorId = proveedorId; }
    public String getMotivo() { return motivo; }
    public UUID getSesionId() { return sesionId; }
    public UUID getTraspasoId() { return traspasoId; }
    public UUID getUsuarioId() { return usuarioId; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
}
