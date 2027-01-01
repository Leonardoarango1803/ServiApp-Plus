package pe.gestion.compartido.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Comprobantes electrónicos de las ventas. Lo implementa el módulo de facturación; ventas lo llama, si está disponible,
 * en tres momentos de una venta detallada. Cada método corre dentro de la transacción de ventas: un
 * {@code ErrorNegocio} revierte la operación completa. Ninguno llama al proveedor: el envío ocurre después del commit.
 * Si el módulo FACTURACION no tiene acceso efectivo en la empresa, los métodos no hacen nada.
 */
public interface ComprobantesVenta {
    String BOLETA = "BOLETA";
    String FACTURA = "FACTURA";
    /** La venta no pide comprobante: solo se admite con la forma de emisión A_PEDIDO. */
    String NINGUNO = "NINGUNO";

    /**
     * La venta se confirmó: se llama al final de la confirmación, con líneas, pagos, stock y documento por cobrar ya
     * registrados en la misma transacción. {@code tipoPedido} es BOLETA, FACTURA,
     * NINGUNO o nulo: nulo es BOLETA con la forma de emisión CADA_VENTA y ninguno con A_PEDIDO. Valida las reglas del
     * comprobante pedido (lanza 422 {@code CLIENTE_SIN_RUC}, {@code COMPRADOR_REQUERIDO} o
     * {@code FACTURA_NO_PERMITIDA}), lo numera y lo deja PENDIENTE; sin cuenta activa o sin serie, deja la venta por
     * emitir.
     */
    void alConfirmar(UUID ventaId, String tipoPedido);

    /** La venta se anuló: emite la nota de crédito por anulación de su comprobante vigente, si lo tiene. */
    void alAnular(UUID ventaId);

    /** Se registró una devolución parcial de la venta: emite la nota de crédito por devolución, si hay comprobante. */
    void alDevolver(UUID ventaId, UUID devolucionId);

    /**
     * Número de la boleta o factura de cada venta (B001-84), en una sola consulta; las que no tienen no aparecen. Un
     * comprobante rechazado no cuenta. Vacío sin el módulo.
     */
    Map<UUID, String> numeros(Collection<UUID> ventaIds);

    /** La venta de un comprobante por su serie y número; una nota de crédito lleva a la venta que corrige. */
    Optional<UUID> ventaDe(String serie, long numero);
}
