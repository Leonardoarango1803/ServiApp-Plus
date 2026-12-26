# tienda/comparativo-sedes (delta)

## ADDED Requirements

### Requirement: Margen de las sedes con ventas sin costo
El margen bruto de cada sede SHALL sumar solo las líneas vendidas con costo, después de descuentos y cupón, y MUST NOT incluir el cargo de envío. Una línea que salió del inventario con costo 0, o sin movimiento, no tiene costo. Cada fila y el total MUST mostrar en `ventaSinCosto` la venta neta que quedó fuera. Si todo lo vendido por una sede no tiene costo, su margen MUST quedar vacío y el total suma el de las demás. Una sede sin ventas detalladas tiene margen 0.

#### Scenario: Un producto sin costo
- **WHEN** "CENTRO" vendió 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo
- **THEN** su margen es 180.00 y su venta sin costo 50.00, y sus ventas siguen en 450.00

#### Scenario: Sede sin ningún costo
- **WHEN** además "MIRAFLORES" vendió solo 4 bolsas de 5.00 sin costo
- **THEN** su margen llega vacío, con 20.00 de venta sin costo, y el total muestra 180.00 de margen y 70.00 de venta sin costo

#### Scenario: Pedido web con envío
- **WHEN** una sede entrega un pedido web con un polo de 40.00, costo 22.00 y 8.00 de envío
- **THEN** sus ventas suman 48.00 y su margen 18.00
