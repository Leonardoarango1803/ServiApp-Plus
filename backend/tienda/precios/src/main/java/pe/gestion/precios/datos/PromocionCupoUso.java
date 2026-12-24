package pe.gestion.precios.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Unidades del cupo de una oferta consumidas por una venta o un pedido web; liberado cuando se anula o cancela. */
@Entity
@Table(name = "promocion_cupo_uso")
public class PromocionCupoUso {

    @Id
    private UUID id = UUID.randomUUID();
    private UUID promocionId;
    private String referencia;
    private String tipo;
    private BigDecimal unidades;
    private boolean liberado;
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    protected PromocionCupoUso() {}

    public PromocionCupoUso(UUID promocionId, String referencia, String tipo, BigDecimal unidades) {
        this.promocionId = promocionId;
        this.referencia = referencia;
        this.tipo = tipo;
        this.unidades = unidades;
    }

    public void liberar() { this.liberado = true; }

    /** El consumo del pedido pasa a la venta que lo entrega. */
    public void pasarAVenta(UUID ventaId) {
        this.referencia = ventaId.toString();
        this.tipo = "VENTA";
    }

    public UUID getPromocionId() { return promocionId; }
    public BigDecimal getUnidades() { return unidades; }
    public boolean isLiberado() { return liberado; }
}
