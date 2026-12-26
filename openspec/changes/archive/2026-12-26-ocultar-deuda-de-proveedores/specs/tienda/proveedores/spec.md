# tienda/proveedores (delta)

## ADDED Requirements

### Requirement: Quién ve la deuda de un proveedor
La deuda de un proveedor SHALL incluirse solo para quien tiene COMPRAS:VER o COMPRAS:PAGAR, en la lista, en la ficha y en la respuesta al registrar, editar o cambiar el estado del proveedor. Para los demás el dato MUST faltar, no llegar en cero. Quien tiene COMPRAS:ANOTAR SHALL seguir buscando proveedores con sus demás datos.

#### Scenario: Quien solo anota
- **WHEN** un usuario que solo tiene COMPRAS:ANOTAR busca "987654" y a "Confecciones Rosita" se le deben 300.00
- **THEN** la encuentra con su teléfono y su lugar, sin el dato de la deuda

#### Scenario: Quien paga
- **WHEN** un usuario que solo tiene COMPRAS:PAGAR hace la misma búsqueda
- **THEN** la ve con una deuda de 300.00

#### Scenario: Quien solo gestiona proveedores
- **WHEN** un usuario que solo tiene COMPRAS:GESTIONAR abre la ficha de "Confecciones Rosita" y corrige su teléfono
- **THEN** ninguna de las dos respuestas incluye la deuda

## MODIFIED Requirements

### Requirement: Deuda y costos del proveedor según la sede
La ficha y la lista de proveedores SHALL mostrar, a quien puede ver la deuda, solo la de sus sedes, y el historial de costos de un producto SHALL incluir solo compras de esas sedes. Los datos del proveedor son de toda la empresa. Un usuario con acceso a todas las sedes ve completos la deuda, si puede verla, y el historial.

#### Scenario: Historial de costos
- **WHEN** CENTRO compró un producto a S/ 8 y NORTE a S/ 9, y un usuario de NORTE pide el historial
- **THEN** ve solo la compra de S/ 9

#### Scenario: Deuda en la lista
- **WHEN** un usuario de NORTE con COMPRAS:VER lista los proveedores y uno tiene deuda solo en CENTRO
- **THEN** lo ve con deuda 0
