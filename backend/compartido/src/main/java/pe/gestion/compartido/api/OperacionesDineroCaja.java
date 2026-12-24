package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Dinero de las finanzas en la caja y en el fondo de guardado: desembolsos, pagos y cobros de préstamos y retiros de
 * cuentas, con cualquier categoría de caja, y sus reversiones. Lo implementa el módulo de caja.
 */
public interface OperacionesDineroCaja {

    /** Movimiento registrado: en la caja indica la sesión; en el fondo, el apartado (nulo para el saldo general). */
    record Movimiento(UUID movimientoId, UUID sesionId, UUID apartadoId) {}

    /** Saldo del fondo de guardado: general, en apartados y total. */
    record SaldoFondo(BigDecimal general, BigDecimal apartados, BigDecimal total) {}

    /** Verdadero si el módulo CAJA tiene acceso efectivo en la empresa. */
    boolean disponible();

    /** Ingreso de efectivo con una categoría de ingreso en la sesión abierta determinable (CAJA_NO_ABIERTA). */
    Movimiento ingresoCaja(UUID sedeId, UUID cajaId, String categoria, BigDecimal monto, String origen,
                           UUID referenciaId, String motivo);

    /** Egreso de efectivo con una categoría de egreso (CAJA_NO_ABIERTA, EFECTIVO_INSUFICIENTE). */
    Movimiento egresoCaja(UUID sedeId, UUID cajaId, String categoria, BigDecimal monto, String origen,
                          UUID referenciaId, String motivo);

    /**
     * Revierte un movimiento de caja en la sesión abierta determinable: un egreso con un ingreso de reversión y un
     * ingreso con un egreso de reversión, con la misma categoría.
     */
    Movimiento revertirCaja(UUID sedeId, UUID cajaId, UUID movimientoId, String origen, String motivo);

    /** Entrada al saldo general o a un apartado del fondo con una categoría de ingreso. */
    Movimiento entradaFondo(UUID sedeId, UUID apartadoId, String categoria, BigDecimal monto, LocalDate fecha,
                            String origen, UUID referenciaId, String motivo);

    /** Salida del saldo general o de un apartado con una categoría de egreso (SALDO_INSUFICIENTE). */
    Movimiento salidaFondo(UUID sedeId, UUID apartadoId, String categoria, BigDecimal monto, LocalDate fecha,
                           String origen, UUID referenciaId, String motivo);

    /** Revierte un movimiento del fondo: una salida vuelve a su apartado (o al general) y una entrada sale de él. */
    Movimiento revertirFondo(UUID sedeId, UUID movimientoId, LocalDate fecha, String origen, String motivo);

    /** Efectivo esperado de las sesiones abiertas de la sede, o de todas las sedes si es nula. */
    BigDecimal efectivoEsperado(UUID sedeId);

    /** Saldo del fondo de la sede, o de todas las sedes si es nula. */
    SaldoFondo saldoFondo(UUID sedeId);
}
