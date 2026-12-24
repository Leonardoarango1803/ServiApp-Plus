package pe.gestion.ventas.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Devolución parcial de una venta detallada: el total devuelto, la parte que redujo su documento por cobrar
 * ({@code aCuenta}) y la que salió de caja en efectivo ({@code efectivo}).
 */
@Entity
@Table(name = "venta_devolucion")
public class VentaDevolucion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID ventaId;
    private UUID sedeId;
    private OffsetDateTime fechaHora;
    private String motivo;
    private UUID almacenId;
    private BigDecimal total;
    private BigDecimal aCuenta = BigDecimal.ZERO;
    private BigDecimal efectivo = BigDecimal.ZERO;
    private UUID movimientoId;
    private UUID cajaSesionId;
    private UUID usuarioId;
    private OffsetDateTime creadoEn;

    protected VentaDevolucion() {}

    public VentaDevolucion(UUID ventaId, UUID sedeId, String motivo, UUID almacenId, BigDecimal total,
                           UUID usuarioId) {
        this.ventaId = ventaId;
        this.sedeId = sedeId;
        this.fechaHora = OffsetDateTime.now();
        this.motivo = motivo;
        this.almacenId = almacenId;
        this.total = total;
        this.usuarioId = usuarioId;
        this.creadoEn = this.fechaHora;
    }

    /** Reembolso: lo que bajó el documento por cobrar y lo que se devolvió en efectivo, con su sesión de caja. */
    public void reembolso(BigDecimal aCuenta, BigDecimal efectivo, UUID cajaSesionId) {
        this.aCuenta = aCuenta;
        this.efectivo = efectivo;
        this.cajaSesionId = cajaSesionId;
    }

    public void setMovimientoId(UUID movimientoId) { this.movimientoId = movimientoId; }
    public UUID getId() { return id; }
    public UUID getVentaId() { return ventaId; }
    public UUID getSedeId() { return sedeId; }
    public OffsetDateTime getFechaHora() { return fechaHora; }
    public String getMotivo() { return motivo; }
    public UUID getAlmacenId() { return almacenId; }
    public BigDecimal getTotal() { return total; }
    public BigDecimal getACuenta() { return aCuenta; }
    public BigDecimal getEfectivo() { return efectivo; }
    public UUID getMovimientoId() { return movimientoId; }
    public UUID getCajaSesionId() { return cajaSesionId; }
    public UUID getUsuarioId() { return usuarioId; }

    /** Línea devuelta: la línea de la venta, la cantidad y su importe neto. */
    @Entity(name = "VentaDevolucionLinea")
    @Table(name = "venta_devolucion_linea")
    public static class Linea {
        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID devolucionId;
        private UUID ventaLineaId;
        private UUID productoId;
        private BigDecimal cantidad;
        private BigDecimal importe;

        protected Linea() {}

        public Linea(UUID devolucionId, UUID ventaLineaId, UUID productoId, BigDecimal cantidad, BigDecimal importe) {
            this.devolucionId = devolucionId;
            this.ventaLineaId = ventaLineaId;
            this.productoId = productoId;
            this.cantidad = cantidad;
            this.importe = importe;
        }

        public UUID getId() { return id; }
        public UUID getDevolucionId() { return devolucionId; }
        public UUID getVentaLineaId() { return ventaLineaId; }
        public UUID getProductoId() { return productoId; }
        public BigDecimal getCantidad() { return cantidad; }
        public BigDecimal getImporte() { return importe; }
    }
}
