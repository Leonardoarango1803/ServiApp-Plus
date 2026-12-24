# Spec Delta

## ADDED Requirements

### Requirement: Pago en línea en la venta de un pedido
Al entregar un pedido pagado en línea, la venta SHALL registrar un pago con el medio `PAGO_EN_LINEA` por el neto cobrado, con la referencia del cobro. Ese pago no se puede cambiar al entregar. Solo un saldo pendiente, si lo hay, se paga con otros medios. El pago en línea MUST NOT sumarse al efectivo de la caja.

#### Scenario: Entrega de un pedido pagado
- **WHEN** se entrega un pedido pagado en línea por 69.20
- **THEN** la venta tiene un pago `PAGO_EN_LINEA` de 69.20 con la referencia del cobro, y el efectivo de la caja no cambia

### Requirement: Anulación de una venta pagada en línea
Anular la venta de un pedido pagado en línea SHALL NOT reembolsar el cobro de forma automática. La respuesta MUST indicar que el cobro sigue aprobado y que el reembolso se hace aparte.

#### Scenario: Anular sin reembolso automático
- **WHEN** se anula la venta de un pedido pagado en línea
- **THEN** el stock vuelve, el cobro sigue `APROBADO` y la respuesta avisa que falta el reembolso
