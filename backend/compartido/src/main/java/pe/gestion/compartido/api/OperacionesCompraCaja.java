package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Dinero de las compras en la caja y en el fondo de guardado: pagos de compras al contado, abonos a proveedores y
 * gastos de recepción, y sus reversiones. Lo implementa el módulo de caja.
 */
public interface OperacionesCompraCaja {

    String ORIGEN_COMPRA = "COMPRA";
    String ORIGEN_ABONO = "ABONO_PROVEEDOR";
    String ORIGEN_GASTO_RECEPCION = "GASTO_RECEPCION";
    String ORIGEN_ANULACION_COMPRA = "ANULACION_COMPRA";
    String ORIGEN_ANULACION_ABONO = "ANULACION_ABONO";
    String ORIGEN_ANULACION_GASTO = "ANULACION_GASTO_RECEPCION";

    /** Categoría de egreso de sistema con la que salen los abonos a proveedores. */
    String CATEGORIA_PAGO_PROVEEDOR = "PAGO_PROVEEDOR";
    /** Categoría de egreso con la que salen los pagos de compras al contado. */
    String CATEGORIA_COMPRA = "COMPRA_MERCADERIA";

    /** Movimiento registrado: en la caja indica la sesión; en el fondo, el apartado (nulo para el saldo general). */
    record Salida(UUID movimientoId, UUID sesionId, UUID apartadoId) {}

    /** Verdadero si el módulo CAJA tiene acceso efectivo en la empresa. */
    boolean disponible();

    /** Naturaleza de una categoría activa de egreso de caja, o error de validación sobre {@code campo}. */
    String naturalezaEgreso(String categoria, String campo);

    /** Egreso de efectivo en la sesión abierta determinable (CAJA_NO_ABIERTA, EFECTIVO_INSUFICIENTE). */
    Salida egresoCaja(UUID sedeId, UUID cajaId, String categoria, BigDecimal monto, UUID proveedorId, String proveedor,
                      UUID empleadoId, String origen, UUID referenciaId, String motivo);

    /** Ingreso de reversión de un egreso, con su misma categoría y naturaleza (CAJA_NO_ABIERTA). */
    Salida revertirEnCaja(UUID sedeId, UUID cajaId, String categoria, BigDecimal monto, UUID proveedorId,
                          String proveedor, String origen, UUID referenciaId, String motivo);

    /** Salida COMPRA_MERCADERIA del saldo general o de un apartado del fondo (SALDO_INSUFICIENTE). */
    Salida salidaFondo(UUID sedeId, UUID apartadoId, UUID proveedorId, String proveedor, BigDecimal monto,
                       LocalDate fecha, String origen, UUID referenciaId, String motivo);

    /** Entrada de reversión al apartado, o al saldo general si el apartado está cerrado o no se indicó. */
    Salida revertirEnFondo(UUID sedeId, UUID apartadoId, UUID proveedorId, String proveedor, BigDecimal monto,
                           LocalDate fecha, String origen, UUID referenciaId, String motivo);
}
