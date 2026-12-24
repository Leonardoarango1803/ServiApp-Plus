package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Dinero de la planilla en la caja y en el fondo de guardado. Lo implementa el módulo de caja. */
public interface PagosPersonalCaja {

    /** Egreso PAGO_PERSONAL hecho desde la caja a nombre de un empleado, que la planilla descuenta como pago a cuenta. */
    record PagoCaja(UUID movimientoId, LocalDate fecha, BigDecimal monto) {}

    /** Movimiento registrado: en la caja indica la sesión; en el fondo, el apartado (nulo para el saldo general). */
    record Salida(UUID movimientoId, UUID sesionId, UUID apartadoId) {}

    /** Verdadero si el módulo CAJA tiene acceso efectivo en la empresa. */
    boolean disponible();

    /** Egreso de efectivo PAGO_PERSONAL en la sesión abierta determinable (CAJA_NO_ABIERTA, EFECTIVO_INSUFICIENTE). */
    Salida pagarDesdeCaja(UUID sedeId, UUID cajaId, UUID empleadoId, BigDecimal monto, UUID pagoId, String motivo);

    /** Ingreso de reversión del pago en la sesión abierta determinable (CAJA_NO_ABIERTA). */
    Salida revertirEnCaja(UUID sedeId, UUID cajaId, UUID empleadoId, BigDecimal monto, UUID pagoId, String motivo);

    /** Salida PAGO_PERSONAL del saldo general o de un apartado del fondo (SALDO_INSUFICIENTE). */
    Salida pagarDesdeFondo(UUID sedeId, UUID apartadoId, String responsable, BigDecimal monto, LocalDate fecha,
                           UUID pagoId, String motivo);

    /** Entrada de reversión al apartado, o al saldo general si el apartado está cerrado o no se indicó. */
    Salida revertirEnFondo(UUID sedeId, UUID apartadoId, BigDecimal monto, LocalDate fecha, UUID pagoId, String motivo);

    /** Egresos PAGO_PERSONAL de la caja a nombre del empleado en la sede y el rango, sin los de la planilla. */
    List<PagoCaja> pagosPersonal(UUID sedeId, UUID empleadoId, LocalDate desde, LocalDate hasta);
}
