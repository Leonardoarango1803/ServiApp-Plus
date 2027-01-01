# tienda/fuentes-reporte (delta)

## ADDED Requirements

### Requirement: Líneas vendidas sin costo
En `VENTAS_LINEAS`, una línea cuyo producto salió del inventario con costo 0, o sin movimiento, SHALL tener vacíos el costo y el margen. La fuente MUST traer el campo `ventaSinCosto`, con la venta neta de esas líneas y 0 en las demás. En una devolución se aplica lo mismo con el costo de su ingreso, y los montos son negativos. Para las mismas ventas sin devoluciones, la suma del margen MUST coincidir con la rentabilidad.

#### Scenario: Un producto sin costo
- **WHEN** se vendieron 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo, y un reporte suma venta neta, costo, margen y venta sin costo
- **THEN** los totales son 450.00, 220.00, 180.00 y 50.00

#### Scenario: Grupo sin ningún costo
- **WHEN** ese reporte se agrupa por producto y se ordena por margen descendente
- **THEN** los polos salen primero con 180.00, y las bolsas al final con el margen vacío y 50.00 de venta sin costo

#### Scenario: Porcentaje sobre la venta con costo
- **WHEN** un reporte agrupado por sede suma esos campos y calcula `margen / (ventaNeta - ventaSinCosto) * 100`
- **THEN** la sede muestra 45.00

#### Scenario: Devolución de un producto sin costo
- **WHEN** se devuelven 2 de esas bolsas
- **THEN** la fila de la devolución tiene vacíos el costo y el margen, y −10.00 de venta sin costo
