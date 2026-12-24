package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Datos de una venta detallada y de sus devoluciones para emitir su comprobante electrónico. Lo implementa ventas; lo
 * usa facturación en la empresa actual.
 */
public interface VentasComprobante {

    /** Cliente de la venta; {@code tipoDocumento} es el código de la lista TIPO_DOCUMENTO (DNI, RUC, CE, PASAPORTE). */
    record Cliente(UUID id, String tipoDocumento, String numeroDocumento, String nombre) {}

    /**
     * Línea con su importe final con IGV: descuento de línea aplicado y cupón o descuento global repartido. El cargo de
     * envío llega como una línea con {@code servicio} verdadero, sin producto, unidad nula y afectación GRAVADO.
     * {@code unidad} es el código de la lista UNIDAD_MEDIDA y {@code afectacion} GRAVADO, EXONERADO o INAFECTO. En una
     * devolución, {@code cantidad} e {@code importe} son lo devuelto.
     */
    record Linea(UUID ventaLineaId, UUID productoId, String codigo, String descripcion, String unidad,
                 BigDecimal cantidad, BigDecimal importe, String afectacion, boolean servicio) {}

    /**
     * Venta con sus líneas, cuya suma de importes es igual a {@code total}. {@code aCuenta} es lo pagado a cuenta
     * (cero si nada) y {@code vencimientoCuenta} el vencimiento de su documento por cobrar.
     */
    record Venta(UUID id, UUID sedeId, long numero, OffsetDateTime fechaHora, String estado, Cliente cliente,
                 List<Linea> lineas, BigDecimal total, BigDecimal aCuenta, LocalDate vencimientoCuenta) {}

    /** Devolución parcial: líneas devueltas, cuya suma de importes es igual a {@code total}. */
    record Devolucion(UUID id, UUID ventaId, OffsetDateTime fechaHora, String motivo, List<Linea> lineas,
                      BigDecimal total) {}

    Optional<Venta> venta(UUID ventaId);

    Optional<Devolucion> devolucion(UUID devolucionId);

    /**
     * Datos del catálogo de un producto para una línea de un comprobante manual: código, descripción (su nombre),
     * unidad (código de UNIDAD_MEDIDA) y afectación; sin línea de venta, cantidad ni importe. Vacío si no existe.
     */
    default Optional<Linea> producto(UUID productoId) {
        return Optional.empty();
    }
}
