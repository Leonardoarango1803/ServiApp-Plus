package pe.gestion.ventas.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "venta")
public class Venta extends EntidadAuditada {

    public static final String CONFIRMADA = "CONFIRMADA";
    public static final String ANULADA = "ANULADA";
    /** Se devolvió todo lo vendido; sigue contando como venta en su fecha y las devoluciones restan en las suyas. */
    public static final String DEVUELTA = "DEVUELTA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private long numero;
    private OffsetDateTime fechaHora;
    private UUID clienteId;
    private UUID almacenId;
    private BigDecimal subtotal;
    private BigDecimal descuento;
    private BigDecimal total;
    private String estado = CONFIRMADA;
    private String motivoAnulacion;
    private UUID anuladaPor;
    private OffsetDateTime anuladaEn;
    private UUID movimientoId;
    private String idempotencia;
    private UUID empleadoId;
    private boolean descuentoPersonal;
    private UUID cargoId;
    private UUID cuponId;
    private String cuponCodigo;
    private BigDecimal descuentoCupon = BigDecimal.ZERO;
    private BigDecimal cargoEnvio = BigDecimal.ZERO;
    private String origen = MOSTRADOR;
    private Long pedidoWebNumero;
    private String canal = MOSTRADOR;

    public static final String MOSTRADOR = "MOSTRADOR";
    public static final String WEB = "WEB";

    protected Venta() {}

    public Venta(UUID sedeId, long numero, UUID clienteId, UUID almacenId, BigDecimal subtotal, BigDecimal descuento,
                 BigDecimal total, String idempotencia) {
        this.sedeId = sedeId;
        this.numero = numero;
        this.fechaHora = OffsetDateTime.now();
        this.clienteId = clienteId;
        this.almacenId = almacenId;
        this.subtotal = subtotal;
        this.descuento = descuento;
        this.total = total;
        this.idempotencia = idempotencia;
    }

    public void anular(String motivo, UUID usuario) {
        this.estado = ANULADA;
        this.motivoAnulacion = motivo;
        this.anuladaPor = usuario;
        this.anuladaEn = OffsetDateTime.now();
    }

    /** Todo lo vendido se devolvió con devoluciones parciales. */
    public void devolver() {
        this.estado = DEVUELTA;
    }

    /** Venta a un empleado: con o sin el descuento de personal, y el cargo si pagó con descuento por planilla. */
    public void personal(UUID empleadoId, boolean descuentoPersonal) {
        this.empleadoId = empleadoId;
        this.descuentoPersonal = descuentoPersonal;
    }

    /** Cupón aplicado a la venta; su descuento va aparte de los descuentos de línea. */
    public void cupon(UUID cuponId, String codigo, BigDecimal descuento) {
        this.cuponId = cuponId;
        this.cuponCodigo = codigo;
        this.descuentoCupon = descuento;
    }

    /** Venta que entrega un pedido de la tienda web; el envío va en el total y no en las líneas. */
    public void dePedidoWeb(long numeroPedido, BigDecimal cargoEnvio, String canal) {
        this.origen = WEB;
        this.canal = canal;
        this.pedidoWebNumero = numeroPedido;
        this.cargoEnvio = cargoEnvio;
    }

    public BigDecimal getCargoEnvio() { return cargoEnvio; }
    public String getOrigen() { return origen; }
    public String getCanal() { return canal; }
    public Long getPedidoWebNumero() { return pedidoWebNumero; }
    public UUID getCuponId() { return cuponId; }
    public String getCuponCodigo() { return cuponCodigo; }
    public BigDecimal getDescuentoCupon() { return descuentoCupon; }
    public UUID getEmpleadoId() { return empleadoId; }
    public boolean isDescuentoPersonal() { return descuentoPersonal; }
    public UUID getCargoId() { return cargoId; }
    public void setCargoId(UUID cargoId) { this.cargoId = cargoId; }
    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public long getNumero() { return numero; }
    public OffsetDateTime getFechaHora() { return fechaHora; }
    public UUID getClienteId() { return clienteId; }
    public UUID getAlmacenId() { return almacenId; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDescuento() { return descuento; }
    public BigDecimal getTotal() { return total; }
    public String getEstado() { return estado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public UUID getAnuladaPor() { return anuladaPor; }
    public OffsetDateTime getAnuladaEn() { return anuladaEn; }
    public UUID getMovimientoId() { return movimientoId; }
    public void setMovimientoId(UUID movimientoId) { this.movimientoId = movimientoId; }
    public String getIdempotencia() { return idempotencia; }
}
