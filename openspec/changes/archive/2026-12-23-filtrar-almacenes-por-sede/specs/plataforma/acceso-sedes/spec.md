## ADDED Requirements

### Requirement: Consultas de almacenes e inventario por sede
El listado y el detalle de almacenes y sus ubicaciones, el stock y la disponibilidad de un producto, el kárdex, la matriz de stock de un modelo y el detalle de un movimiento de inventario SHALL aplicar las reglas de consultas limitadas a las sedes del usuario.

#### Scenario: Almacenes por sede
- **WHEN** un usuario con ALMACENES:VER de la sede "CENTRO" lista los almacenes
- **THEN** solo ve los almacenes de "CENTRO"
