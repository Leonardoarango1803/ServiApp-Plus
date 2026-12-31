# Design

## Context

Es la misma causa que en #50 y #51. Hibernate, al bloquear una fila que la transacción ya había cargado, espera el turno pero devuelve el objeto viejo. Ninguna de estas entidades tiene versión, así que el cambio de la otra persona se pisa sin aviso.

| Dónde se lee antes de bloquear | Efecto |
|---|---|
| `CuentasAutomaticasServicio.cuentaDe` carga la cuenta para ver si está activa | Se pierde una entrada: ventas, cobros y reporte del día |
| `CuentasServicio.confirmar` carga la liquidación | El abono se cuenta dos veces |
| `CuentasServicio.anularMovimiento` carga el movimiento | Se anula dos veces |
| `PrestamosServicio.anularPago` carga el pago | Se anula dos veces |
| Listas, vencimientos y detalle de préstamos, y listas de gastos fijos y alquileres | Se muestran o recalculan datos viejos |

Las ventas de una misma sede no chocan entre sí, porque antes esperan el correlativo. Sí pueden chocar un cobro con una venta, dos cobros o ventas de sedes que comparten la cuenta.

## Goals / Non-Goals

**Goals:** que el saldo de una cuenta sea siempre la suma de sus movimientos y que ninguna anulación o confirmación se aplique dos veces.

**Non-Goals:** cambiar el orden de bloqueos o los cálculos.

## Decisions

### D1. Recargar en el mismo método que bloquea

Los métodos `bloquear` de `LibroCuentas`, `PrestamosServicio`, `GastosFijosServicio` y `AlquileresServicio` recargan la fila con `em.refresh` después de bloquearla. Lo mismo `bloquearObligacion`. Así quedan cubiertos todos los que los usan, y los que se agreguen después.

Una misma operación puede mover dos veces la misma cuenta, por ejemplo una venta con Yape y Plin en el mismo banco. La consulta que bloquea guarda antes los cambios pendientes, así que recargar no los pierde. La tarea 1.3 lo comprueba.

Descartado: quitar la lectura previa de `cuentaDe`. Arregla el caso principal, pero cualquier lectura nueva volvería a traer el error.

Descartado: sumar el saldo con una instrucción SQL. Obliga a cambiar todos los controles de saldo.

### D2. Liquidación, movimiento y pago

- `confirmar` recarga la liquidación después de bloquearla, y así también cuenta una venta que entró durante la espera.
- `anularMovimiento` recarga el movimiento con la cuenta ya bloqueada.
- `anularPago` de préstamos recarga el pago con el préstamo ya bloqueado.

La segunda petición encuentra el estado nuevo y responde el 409 de siempre.

### D3. Los saldos ya guardados no se tocan

`backend/README.md` incluirá cuatro consultas de solo lectura: cuentas cuyo saldo no coincide con sus movimientos, lo que se anuló o confirmó dos veces, tarjetas con dinero por liquidar fuera de sus grupos y préstamos cuya deuda no coincide con sus pagos.

- Si sobra un movimiento, sirve el ajuste al extracto que ya existe, salvo en las cuentas de tarjeta. Esas y los préstamos se revisan a mano.
- Si el saldo no sumó un cobro, el ajuste no sirve: compara el extracto con los movimientos, que están completos, y no encuentra diferencia. Se comprobó al programarlo. La guía trae la instrucción para igualar esa cuenta a sus movimientos, una vez revisada.

Descartado: recalcular los saldos en una migración. Cambiaría dinero sin que la tienda lo revise.

## Risks / Trade-offs

- [Recargar descartaría un cambio que no se guardó] → la consulta de bloqueo guarda antes lo pendiente; lo cubren la tarea 1.3 y la suite completa.
- [Una lectura más por fila bloqueada, también en listas largas] → es por id y sobre filas ya bloqueadas. Las listas ya bloquean una por una.
- [Las pruebas simultáneas pueden pasar por casualidad] → cada una fuerza el cruce con `aLaVez`.

## Migration Plan

Sin migración. Para volver atrás basta el código anterior.

## Open Questions

Ninguna.
