# tienda/movimientos-inventario (delta)

## ADDED Requirements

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
