## ADDED Requirements

### Requirement: Cambio en lote con productos sin precio
Un cambio en lote por porcentaje MUST omitir los productos sin precio, con el motivo `SIN_PRECIO`. Un cambio en lote al precio sugerido SHALL ponerles precio si tienen costo.

#### Scenario: Porcentaje sobre un producto sin precio
- **WHEN** se simula un aumento del 8 % en una categoría con un producto sin precio
- **THEN** ese producto aparece omitido con el motivo `SIN_PRECIO`

#### Scenario: Precio sugerido para un producto sin precio
- **WHEN** se aplica el precio sugerido a un producto sin precio, con costo 20.00 y margen objetivo 40 %
- **THEN** el producto queda a 28.00 y deja de estar sin precio

## MODIFIED Requirements

### Requirement: Productos con margen bajo
Un usuario con PRECIOS:VER SHALL consultar los productos activos cuyo margen real (precio base sobre costo base) es menor que su margen objetivo, con costo, precio, margen real, margen objetivo, precio sugerido y diferencia, filtrables por categoría y ordenados por la mayor brecha. MUST NOT incluir los productos sin precio.

#### Scenario: Costo que subió
- **WHEN** un ingreso de mercadería sube el costo promedio de "MART-01" a 22.00 con precio 28.00 y margen objetivo 40 %
- **THEN** "MART-01" aparece con margen real 27.27 %, objetivo 40 % y precio sugerido 30.80

#### Scenario: Producto sin precio
- **WHEN** un producto tiene costo 20.00 y no tiene precio
- **THEN** no aparece entre los productos con margen bajo
