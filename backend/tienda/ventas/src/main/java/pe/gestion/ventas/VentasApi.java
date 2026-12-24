package pe.gestion.ventas;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** API pública de ventas para otros módulos (caja, simuladores). */
public interface VentasApi {

    /**
     * Línea de una venta detallada confirmada: {@code bruto} = cantidad × precio, {@code descuento} de la línea y
     * {@code cuponProrrateado}, la parte del cupón de la venta que le corresponde. {@code fecha} es la fecha de Lima.
     */
    /** {@code canal}: MOSTRADOR, WHATSAPP o WEB; {@code cuponId}: el cupón de la venta, si tuvo. */
    record LineaVendida(UUID ventaId, LocalDate fecha, UUID sedeId, UUID productoId, BigDecimal cantidad,
                        BigDecimal precioUnitario, BigDecimal bruto, BigDecimal descuento, BigDecimal cuponProrrateado,
                        UUID promocionId, UUID movimientoId, String canal, UUID cuponId) {

        public LineaVendida(UUID ventaId, LocalDate fecha, UUID sedeId, UUID productoId, BigDecimal cantidad,
                            BigDecimal precioUnitario, BigDecimal bruto, BigDecimal descuento,
                            BigDecimal cuponProrrateado, UUID promocionId, UUID movimientoId) {
            this(ventaId, fecha, sedeId, productoId, cantidad, precioUnitario, bruto, descuento, cuponProrrateado,
                    promocionId, movimientoId, "MOSTRADOR", null);
        }

        public BigDecimal neto() {
            return bruto.subtract(descuento).subtract(cuponProrrateado);
        }
    }

    /**
     * Líneas de las ventas detalladas no anuladas entre {@code desde} y {@code hasta} (fechas de Lima), de una sede
     * (nula = todas) y de unos productos (nula o vacía = todos), ordenadas por fecha y venta.
     */
    default List<LineaVendida> lineasVendidas(LocalDate desde, LocalDate hasta, UUID sedeId,
                                              Collection<UUID> productoIds) {
        return lineasVendidas(desde, hasta, sedeId, productoIds, null);
    }

    /** Lo mismo, solo de las ventas de los canales indicados (nula o vacía = todos). */
    List<LineaVendida> lineasVendidas(LocalDate desde, LocalDate hasta, UUID sedeId, Collection<UUID> productoIds,
                                      Collection<String> canales);

    /** Modo de ventas vigente en la sede: REPORTE_DIARIO, DETALLADO o AMBOS. */
    String modo(UUID sedeId);

    /**
     * Suma los montos por medio de pago de un cierre de caja al reporte diario de la sede y fecha, creándolo si no
     * existe. El aporte queda en el historial del reporte con su sesión de origen.
     */
    void aportarCierre(UUID sedeId, LocalDate fecha, Map<String, BigDecimal> montos, UUID sesionId);

    /** Registra el sobrante de un cierre clasificado como venta sin registro. */
    void registrarVentaSinRegistro(UUID sedeId, LocalDate fecha, String medioPago, BigDecimal monto, UUID sesionId);

    /** Línea de un pedido web con su precio y descuento congelados. */
    record LineaPedido(UUID productoId, BigDecimal cantidad, BigDecimal precioBase, BigDecimal precioUnitario,
                       BigDecimal descuento, String origen, UUID promocionId, String promocion) {}

    /**
     * Pago de la entrega de un pedido. El medio de pago en línea exige la {@code referencia} del cobro: solo lo pasa
     * la tienda web para un pedido pagado en línea.
     */
    record PagoPedido(String medioPago, BigDecimal monto, String referencia) {

        public PagoPedido(String medioPago, BigDecimal monto) {
            this(medioPago, monto, null);
        }
    }

    /**
     * Cliente al que se emite el comprobante de un pedido, con los datos del alta de clientes: {@code tipoDocumento} es
     * el código de la lista TIPO_DOCUMENTO (DNI, RUC, CE, PASAPORTE). Si ya existe un cliente con ese documento se usa
     * ese; si no, se crea.
     */
    record ClienteDocumento(String tipoDocumento, String numeroDocumento, String nombre) {}

    /**
     * Pedido web que se entrega como venta. {@code pedidoRef} es la referencia de su reserva de stock y de su uso de
     * cupón; {@code cajaId} nulo usa la caja abierta del usuario, como en el mostrador. {@code comprobante} es el
     * comprobante pedido (BOLETA, FACTURA, NINGUNO o nulo: el de la forma de emisión de la empresa) y {@code cliente},
     * opcional, a quién se emite.
     */
    record PedidoVenta(String pedidoRef, long pedidoNumero, UUID sedeId, UUID almacenId, List<LineaPedido> lineas,
                       UUID cuponId, String cupon, BigDecimal descuentoCupon, BigDecimal cargoEnvio,
                       List<PagoPedido> pagos, UUID cajaId, String canal, String comprobante,
                       ClienteDocumento cliente) {

        public PedidoVenta(String pedidoRef, long pedidoNumero, UUID sedeId, UUID almacenId, List<LineaPedido> lineas,
                           UUID cuponId, String cupon, BigDecimal descuentoCupon, BigDecimal cargoEnvio,
                           List<PagoPedido> pagos, UUID cajaId, String canal) {
            this(pedidoRef, pedidoNumero, sedeId, almacenId, lineas, cuponId, cupon, descuentoCupon, cargoEnvio, pagos,
                    cajaId, canal, null, null);
        }

        public PedidoVenta(String pedidoRef, long pedidoNumero, UUID sedeId, UUID almacenId, List<LineaPedido> lineas,
                           UUID cuponId, String cupon, BigDecimal descuentoCupon, BigDecimal cargoEnvio,
                           List<PagoPedido> pagos, UUID cajaId) {
            this(pedidoRef, pedidoNumero, sedeId, almacenId, lineas, cuponId, cupon, descuentoCupon, cargoEnvio, pagos,
                    cajaId, "WEB");
        }
    }

    /** Venta registrada para un pedido. */
    record VentaPedido(UUID ventaId, long numero, BigDecimal total) {}

    /**
     * Registra la venta de un pedido sin recalcular precios, con el canal del pedido: saca el stock, libera la reserva
     * y pasa a la venta el uso del cupón y el cupo de las ofertas, en la transacción del que llama. Al final avisa a
     * facturación del comprobante pedido; si lo rechaza, todo se revierte. Exige el permiso {@code VENTAS:CREAR}. Si no alcanza el stock lanza
     * 422 {@code SIN_STOCK}. Repetirlo para el mismo pedido devuelve la misma venta.
     */
    VentaPedido registrarDePedido(PedidoVenta pedido);

    /** Estado de la venta (CONFIRMADA, DEVUELTA o ANULADA), si existe. */
    Optional<String> estadoVenta(UUID ventaId);

    // ---------- Clientes para la mesa de ayuda ----------

    record ClienteContacto(UUID id, String nombre, String tipoDocumento, String numeroDocumento, String telefono) {}

    record VentaResumen(UUID id, long numero, OffsetDateTime fecha, BigDecimal total, String estado, String canal) {}

    /** Cliente con su saldo por cobrar y sus últimas ventas (las más recientes primero). */
    record ResumenCliente(ClienteContacto cliente, BigDecimal saldo, List<VentaResumen> ultimasVentas) {}

    /**
     * Clientes activos cuyo teléfono coincide con el dado en sus últimos 9 dígitos (el número peruano sin +51). Vacío
     * si el teléfono tiene menos de 9 dígitos.
     */
    List<ClienteContacto> clientesPorTelefono(String telefono);

    /** Cliente con su saldo y sus últimas 5 ventas, si existe. */
    Optional<ResumenCliente> resumenCliente(UUID clienteId);

    /** Registra un cliente con su documento, como el alta de clientes (409 si el documento ya existe). */
    ClienteContacto crearCliente(String tipoDocumento, String numeroDocumento, String nombre, String telefono);
}
