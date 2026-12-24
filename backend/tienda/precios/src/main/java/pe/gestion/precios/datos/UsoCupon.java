package pe.gestion.precios.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** El uso de un cupón en una venta; anulado cuando la venta se anula. */
@Entity
@Table(name = "uso_cupon")
public class UsoCupon {

    @Id
    private UUID id = UUID.randomUUID();
    private UUID ventaId;
    private String pedidoRef;
    private UUID cuponId;
    private UUID sedeId;
    private LocalDate fecha;
    private BigDecimal descuento;
    private boolean anulado;

    protected UsoCupon() {}

    public UsoCupon(UUID ventaId, UUID cuponId, UUID sedeId, LocalDate fecha, BigDecimal descuento) {
        this.ventaId = ventaId;
        this.cuponId = cuponId;
        this.sedeId = sedeId;
        this.fecha = fecha;
        this.descuento = descuento;
    }

    /** Uso reservado por un pedido web, sin venta todavía. */
    public static UsoCupon dePedido(String pedidoRef, UUID cuponId, UUID sedeId, LocalDate fecha,
                                    BigDecimal descuento) {
        UsoCupon u = new UsoCupon(null, cuponId, sedeId, fecha, descuento);
        u.pedidoRef = pedidoRef;
        return u;
    }

    /** El uso del pedido pasa a la venta que lo entrega. */
    public void pasarAVenta(UUID ventaId, LocalDate fecha) {
        this.ventaId = ventaId;
        this.fecha = fecha;
    }

    public void anular() { this.anulado = true; }

    public UUID getCuponId() { return cuponId; }
    public UUID getVentaId() { return ventaId; }
    public boolean isAnulado() { return anulado; }
}
