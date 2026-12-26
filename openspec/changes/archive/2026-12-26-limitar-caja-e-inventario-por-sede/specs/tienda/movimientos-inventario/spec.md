# tienda/movimientos-inventario (delta)

## ADDED Requirements

### Requirement: Movimientos en almacenes de otra sede
Un ingreso, una salida, una transferencia o un ajuste en un almacén de una sede sin acceso para el usuario MUST responder 403 `SEDE_NO_PERMITIDA` y no mover stock. Vale también para el ingreso masivo y por archivo. Si la sede está cerrada, MUST responder 409 `SEDE_INACTIVA`.

#### Scenario: Salida ajena
- **WHEN** un usuario con acceso solo a "NORTE" registra una merma en un almacén de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el stock no cambia

#### Scenario: Ajuste ajeno
- **WHEN** ese usuario ajusta un conteo en ese almacén
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, sin mostrar el stock del sistema

### Requirement: Reversión de movimientos de otra sede
Revertir un movimiento MUST exigir acceso a las sedes de todas sus líneas. Sin él, el sistema MUST responder 403 `SEDE_NO_PERMITIDA` y no revertir ninguna. Un movimiento sin líneas SHALL poder verlo y revertirlo solo quien tiene acceso a todas las sedes. Las reversiones que hace el sistema al anular una venta SHALL seguir igual.

#### Scenario: Reversión ajena
- **WHEN** un usuario con acceso solo a "NORTE" revierte un ingreso de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el movimiento sigue vigente

### Requirement: Repetición de movimientos de otra sede
Repetir una `Idempotency-Key` de inventario SHALL mostrar solo las líneas de las sedes del usuario. Si ninguna lo es, MUST responder 403 `SEDE_NO_PERMITIDA`, sin mostrar el movimiento ni registrar otro.

#### Scenario: Clave de otra sede
- **WHEN** un usuario con acceso solo a "NORTE" repite la clave de un ingreso de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no ve productos ni costos

## MODIFIED Requirements

### Requirement: Transferencias entre almacenes y ubicaciones
El sistema SHALL registrar transferencias entre almacenes de una misma sede o entre ubicaciones de un mismo almacén, descontando del origen y sumando al destino en una sola operación atómica. Una transferencia entre almacenes de sedes distintas MUST rechazarse: con 403 `SEDE_NO_PERMITIDA` si el usuario no tiene acceso a las dos, y con 409 `TRASLADO_REQUERIDO` si lo tiene. La mercadería entre sedes se mueve con un traslado, que tiene despacho, tránsito y recepción.

#### Scenario: Reposición de tienda
- **WHEN** se transfieren 20 unidades de ALM-01 Estante 4 a TIENDA
- **THEN** ALM-01 Estante 4 disminuye en 20, TIENDA aumenta en 20 y ambos kárdex reflejan el movimiento

#### Scenario: Almacenes de sedes distintas
- **WHEN** alguien con acceso a las dos sedes intenta transferir 10 unidades del almacén de la sede "CENTRO" al almacén TIENDA de la sede "MIRAFLORES"
- **THEN** recibe 409 `TRASLADO_REQUERIDO` y el stock no cambia

#### Scenario: Transferencia a una sede sin acceso
- **WHEN** un usuario con acceso solo a "NORTE" transfiere de un almacén de "NORTE" a uno de "CENTRO"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA` y el stock no cambia
