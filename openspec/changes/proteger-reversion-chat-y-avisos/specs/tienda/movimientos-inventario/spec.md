## ADDED Requirements

### Requirement: Reversión a mano solo de movimientos propios del inventario
Un usuario SHALL revertir a mano solo los movimientos registrados en el propio inventario: ingresos, salidas, transferencias y ajustes. Revertir a mano el movimiento de una venta, una devolución de venta, una recepción de compra o un traslado entre sedes (envío, recepción o anulación) MUST responder 422 `MOVIMIENTO_DE_DOCUMENTO` sin cambiar el stock, con un mensaje que diga cómo corregirlo. Un movimiento de una sede ajena MUST responder como hoy, sin decir de qué documento es.

#### Scenario: Movimiento de una venta
- **WHEN** un usuario revierte a mano la salida que registró la venta B001-00000045
- **THEN** el sistema responde 422 `MOVIMIENTO_DE_DOCUMENTO`, el stock no cambia, la venta sigue vigente y el mensaje dice que se anule la venta o se registre una devolución

#### Scenario: Devolución de venta
- **WHEN** un usuario revierte a mano el ingreso de una devolución de venta
- **THEN** el sistema responde 422 `MOVIMIENTO_DE_DOCUMENTO` y el mensaje dice que se corrija con un ajuste de inventario

#### Scenario: Ingreso de una recepción de compra aprobada
- **WHEN** un usuario revierte a mano el ingreso de una recepción de compra aprobada
- **THEN** el sistema responde 422 `MOVIMIENTO_DE_DOCUMENTO` y el mensaje dice que se corrija con un ajuste de inventario

#### Scenario: Envío de un traslado
- **WHEN** un usuario revierte a mano la salida que registró el envío de un traslado
- **THEN** el sistema responde 422 `MOVIMIENTO_DE_DOCUMENTO` y el mensaje dice que se anule el traslado si sigue en camino, o que se registre otro traslado o un ajuste si ya se recibió o se anuló

#### Scenario: Ingreso de la anulación de un traslado
- **WHEN** un usuario revierte a mano el ingreso que devolvió al origen la anulación de un traslado
- **THEN** el sistema responde 422 `MOVIMIENTO_DE_DOCUMENTO` y el stock no cambia

#### Scenario: Anulación de la venta
- **WHEN** se anula la venta B001-00000045
- **THEN** su salida se revierte como hoy

#### Scenario: Merma registrada a mano
- **WHEN** un usuario revierte a mano una salida por MERMA
- **THEN** el stock vuelve como hoy
