package pe.gestion.precios.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Una promoción aplicada en una línea de una venta. */
@Entity
@Table(name = "uso_promocion")
public class UsoPromocion {

    @Id
    private UUID id;
    private UUID ventaId;
    private UUID ventaLineaId;
    private UUID promocionId;
    private UUID sedeId;
    private LocalDate fecha;
    private BigDecimal unidades;
    private BigDecimal descuento;
    private boolean anulado;

    protected UsoPromocion() {}

    public UsoPromocion(UUID ventaId, UUID ventaLineaId, UUID promocionId, UUID sedeId, LocalDate fecha,
                        BigDecimal unidades, BigDecimal descuento) {
        this.id = UUID.randomUUID();
        this.ventaId = ventaId;
        this.ventaLineaId = ventaLineaId;
        this.promocionId = promocionId;
        this.sedeId = sedeId;
        this.fecha = fecha;
        this.unidades = unidades;
        this.descuento = descuento;
    }

    public void anular() { this.anulado = true; }

    public UUID getPromocionId() { return promocionId; }
    public boolean isAnulado() { return anulado; }
}
