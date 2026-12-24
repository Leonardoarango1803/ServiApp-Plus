# Spec Delta

## MODIFIED Requirements

### Requirement: Transferencias entre almacenes y ubicaciones
El sistema SHALL registrar transferencias entre almacenes de una misma sede o entre ubicaciones de un mismo almacén, descontando del origen y sumando al destino en una sola operación atómica. Una transferencia entre almacenes de sedes distintas MUST rechazarse con 409 `TRASLADO_REQUERIDO`: la mercadería entre sedes se mueve con un traslado, que tiene despacho, tránsito y recepción.

#### Scenario: Reposición de tienda
- **WHEN** se transfieren 20 unidades de ALM-01 Estante 4 a TIENDA
- **THEN** ALM-01 Estante 4 disminuye en 20, TIENDA aumenta en 20 y ambos kárdex reflejan el movimiento

#### Scenario: Almacenes de sedes distintas
- **WHEN** se intenta transferir 10 unidades del almacén de la sede "CENTRO" al almacén TIENDA de la sede "MIRAFLORES"
- **THEN** recibe 409 `TRASLADO_REQUERIDO` y el stock no cambia
