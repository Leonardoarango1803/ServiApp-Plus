# Design

## Context

El cálculo previo no guarda nada, así que se puede repetir sin límite. Cada respuesta decía si un monto pasaba del próximo pago menos la deuda.

## Decisions

### D1. El aviso solo viene de una operación registrada

Registrar una venta o un consumo mueve stock, caja o el reporte del día, y deja un cargo a nombre de la persona. Averiguar un sueldo así exige varias operaciones con rastro, cada una con su usuario.

Descartado: redondear el pago estimado o limitar los cálculos por usuario. Reducen la precisión, pero no cierran la fuga.

### D2. El campo se quita del cálculo previo

No queda como un valor siempre vacío: la pantalla podría entender que la deuda no supera el pago.

## Risks / Trade-offs

- [El cajero avisa a su compañera con la compra ya cargada] → La venta se puede anular, y la anulación quita el cargo.
- [Quien también puede anular podría registrar y anular ventas, o consumos en una sede con total del día, para averiguar un sueldo] → Queda rastro: la venta y su anulación, con su usuario; el consumo, su cargo y cada cambio del reporte del día, también con su usuario. La anulación de un consumo no aparece todavía en la auditoría.
- [Si se corta la conexión y la venta se repite con la misma clave, el aviso no vuelve a salir] → Recalcularlo permitiría consultarlo después sin registrar nada.
