# tienda/movimientos-inventario (delta)

## ADDED Requirements

### Requirement: Movimientos que no se revierten a mano
Revertir a mano el movimiento que creó un traslado, una venta, una devolución de venta o una recepción de compra MUST responder 409 `MOVIMIENTO_CON_ORIGEN`, sin cambiar el stock, e indicar cómo corregirlo. Sin acceso a la sede SHALL responder antes el 403. Los movimientos registrados a mano SHALL poder revertirse, también los de motivo COMPRA. La anulación de una venta SHALL seguir revirtiendo el suyo.

#### Scenario: Despacho de un traslado
- **WHEN** se revierte a mano el movimiento de despacho de TR-CENTRO-000001, en camino con 20 unidades
- **THEN** el sistema responde 409 `MOVIMIENTO_CON_ORIGEN`, el stock no cambia y el traslado se puede recibir

#### Scenario: Movimiento de una venta
- **WHEN** se revierte a mano la salida de una venta confirmada
- **THEN** el sistema responde 409 `MOVIMIENTO_CON_ORIGEN`, y la venta se puede anular después

#### Scenario: Recepción aprobada
- **WHEN** se revierte a mano el ingreso de la recepción R-0012
- **THEN** el sistema responde 409 `MOVIMIENTO_CON_ORIGEN` e indica usar un ajuste

#### Scenario: Ingreso manual por compra
- **WHEN** se revierte un ingreso de 100 unidades registrado a mano con motivo COMPRA
- **THEN** se crea el movimiento inverso de -100

### Requirement: Una sola reversión por movimiento
Un movimiento MUST NOT revertirse más de una vez, aunque las solicitudes lleguen a la vez. La segunda SHALL responder 409 y no cambiar el stock.

#### Scenario: Dos reversiones a la vez
- **WHEN** dos personas revierten a la vez un ingreso de 10 unidades de un producto con 30
- **THEN** una recibe 201, la otra 409, y el stock queda en 20

### Requirement: Almacén que cambia durante un movimiento
Si la sede o el estado de un almacén cambia mientras se registra un movimiento en él, el sistema MUST responder 409 `ALMACEN_CAMBIO`, sin mover stock. Vale también para traslados, ventas y devoluciones.

#### Scenario: Mudanza simultánea
- **WHEN** un ingreso en un almacén vacío de "NORTE" espera a una mudanza que lo pasa a "CENTRO"
- **THEN** el ingreso responde 409 `ALMACEN_CAMBIO` y el almacén queda en "CENTRO" sin stock

#### Scenario: Ingreso que llega primero
- **WHEN** la mudanza de ese almacén espera a un ingreso de 5 unidades que ya empezó
- **THEN** el ingreso se registra, la mudanza responde 409 y el almacén sigue en "NORTE"
