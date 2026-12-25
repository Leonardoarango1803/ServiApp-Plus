## MODIFIED Requirements

### Requirement: Costo promedio
El sistema SHALL recalcular el costo promedio ponderado del producto con cada ingreso que tenga costo. Si el producto no tenía costo, el del ingreso MUST valer para todo su stock.

#### Scenario: Promedio tras dos compras
- **WHEN** un producto con 10 unidades a 10.00 recibe 10 unidades a 20.00
- **THEN** su costo promedio queda en 15.00

#### Scenario: Primer costo de un producto con stock
- **WHEN** un producto sin costo con 10 unidades recibe 5 unidades a 20.00
- **THEN** su costo promedio queda en 20.00
