# tienda/campanas (delta)

## ADDED Requirements

### Requirement: Ventas sin costo en los resultados de una campaña
El margen de los resultados de una campaña SHALL sumar solo las líneas vendidas con costo, en total, por canal y en el período base. Una línea que salió del inventario con costo 0, o sin movimiento, no tiene costo. Unidades, descuento y venta MUST sumar todas. Si nada de lo vendido tiene costo, `costo` y `margen` MUST quedar vacíos. La respuesta MUST traer las unidades y la venta neta sin costo, y los productos vendidos así en la campaña.

#### Scenario: Un producto sin costo
- **WHEN** una campaña vendió 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo
- **THEN** la venta neta es 450.00, el margen 180.00 y la venta neta sin costo 50.00, y las bolsas aparecen entre los productos sin costo con 10 unidades

#### Scenario: Canal sin ningún costo
- **WHEN** en esa campaña los polos se vendieron por WhatsApp y las bolsas en la página
- **THEN** WhatsApp muestra un margen de 180.00 y la página lo muestra vacío

#### Scenario: Producto que recibió su costo a mitad de la campaña
- **WHEN** se vendieron 5 bolsas de 5.00 sin costo y otras 5 cuando ya costaban 3.00
- **THEN** la venta neta es 50.00, el margen 10.00 y la venta neta sin costo 25.00

#### Scenario: Campaña sin ventas
- **WHEN** se consulta una campaña que todavía no vendió nada
- **THEN** el costo y el margen son 0 y no hay productos sin costo
