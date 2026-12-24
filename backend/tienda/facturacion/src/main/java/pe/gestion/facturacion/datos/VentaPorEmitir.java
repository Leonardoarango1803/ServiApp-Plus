package pe.gestion.facturacion.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Venta que debía llevar comprobante y no lo tiene vigente: sin cuenta activa ({@value #SIN_CUENTA}) o sin serie o
 * código de establecimiento en su sede ({@value #SIN_SERIE}) al confirmarse, o con su comprobante rechazado
 * ({@value #RECHAZADO}) o dado de baja ({@value #BAJA}). Sale de la lista al emitirse su comprobante o al anularse la
 * venta. {@code tipo} es el comprobante pedido (BOLETA o FACTURA).
 */
@Entity(name = "VentaPorEmitir")
@Table(name = "venta_por_emitir")
public class VentaPorEmitir {

    public static final String SIN_CUENTA = "SIN_CUENTA";
    public static final String SIN_SERIE = "SIN_SERIE";
    public static final String RECHAZADO = "RECHAZADO";
    public static final String BAJA = "BAJA";

    @Id
    public UUID ventaId;
    public UUID sedeId;
    /** Número correlativo de la venta en su sede. */
    public Long ventaNumero;
    public String tipo;
    public String motivo;
    public LocalDate fechaVenta;
    public BigDecimal total;
    public String clienteNombre;
    public OffsetDateTime creadoEn = OffsetDateTime.now();
}
