## ADDED Requirements

### Requirement: Deuda y costos del proveedor según la sede
La ficha y la lista de proveedores SHALL mostrar la deuda de las sedes del usuario, y el historial de costos de un producto SHALL incluir solo compras de esas sedes. Los datos del proveedor son de toda la empresa. Un usuario con acceso a todas las sedes ve la deuda y el historial completos.

#### Scenario: Historial de costos
- **WHEN** CENTRO compró un producto a S/ 8 y NORTE a S/ 9, y un usuario de NORTE pide el historial
- **THEN** ve solo la compra de S/ 9

#### Scenario: Deuda en la lista
- **WHEN** un usuario de NORTE lista los proveedores y uno tiene deuda solo en CENTRO
- **THEN** lo ve con deuda 0
