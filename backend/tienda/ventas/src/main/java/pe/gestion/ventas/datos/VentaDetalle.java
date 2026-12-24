package pe.gestion.ventas.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Líneas y pagos de una venta. */
public final class VentaDetalle {

    private VentaDetalle() {}

    @Entity(name = "VentaLinea")
    @Table(name = "venta_linea")
    public static class Linea {
        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID ventaId;
        private UUID productoId;
        private BigDecimal cantidad;
        private BigDecimal precioUnitario;
        private BigDecimal descuento;
        private BigDecimal subtotal;
        private UUID promocionId;
        private String promocionNombre;
        private String origenDescuento;

        protected Linea() {}

        public Linea(UUID ventaId, UUID productoId, BigDecimal cantidad, BigDecimal precioUnitario,
                     BigDecimal descuento, BigDecimal subtotal) {
            this.ventaId = ventaId;
            this.productoId = productoId;
            this.cantidad = cantidad;
            this.precioUnitario = precioUnitario;
            this.descuento = descuento;
            this.subtotal = subtotal;
        }

        public UUID getId() { return id; }
        public UUID getVentaId() { return ventaId; }
        public UUID getProductoId() { return productoId; }
        public BigDecimal getCantidad() { return cantidad; }
        public BigDecimal getPrecioUnitario() { return precioUnitario; }
        public BigDecimal getDescuento() { return descuento; }
        public BigDecimal getSubtotal() { return subtotal; }
        public UUID getPromocionId() { return promocionId; }
        public String getPromocionNombre() { return promocionNombre; }
        public String getOrigenDescuento() { return origenDescuento; }

        /** Origen del descuento de la línea y, si es una promoción, cuál. */
        public Linea origen(String origen, UUID promocionId, String promocionNombre) {
            this.origenDescuento = origen;
            this.promocionId = promocionId;
            this.promocionNombre = promocionNombre;
            return this;
        }
    }

    @Entity(name = "VentaPago")
    @Table(name = "venta_pago")
    public static class Pago {
        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID ventaId;
        private String medioPago;
        private BigDecimal monto;
        /** Referencia del pago fuera de la tienda: el cobro en línea del pedido. */
        private String referencia;

        protected Pago() {}

        public Pago(UUID ventaId, String medioPago, BigDecimal monto) {
            this(ventaId, medioPago, monto, null);
        }

        public Pago(UUID ventaId, String medioPago, BigDecimal monto, String referencia) {
            this.ventaId = ventaId;
            this.medioPago = medioPago;
            this.monto = monto;
            this.referencia = referencia;
        }

        public UUID getId() { return id; }
        public UUID getVentaId() { return ventaId; }
        public String getMedioPago() { return medioPago; }
        public BigDecimal getMonto() { return monto; }
        public String getReferencia() { return referencia; }
    }
}
