# tienda/rentabilidad (delta)

## ADDED Requirements

### Requirement: Ventas sin costo en la rentabilidad
El margen de cada fila y del total SHALL sumar solo las líneas vendidas con costo. El margen sobre la venta SHALL calcularse contra la venta neta con costo. Unidades, descuentos y venta MUST sumar todas las líneas. Cada fila y el total MUST mostrar las unidades y la venta neta sin costo. Si nada de una fila tiene costo, su costo, su margen, sus porcentajes y su participación MUST quedar vacíos, y al ordenar por margen o por margen sobre la venta MUST ir al final.

#### Scenario: Un producto sin costo
- **WHEN** en el rango se vendieron 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo
- **THEN** el total muestra venta neta 450.00, costo 220.00, margen 180.00, margen sobre la venta 45.00 y venta neta sin costo 50.00

#### Scenario: Orden por margen
- **WHEN** se ordena por margen un rango con bolsas sin costo y un polo vendido por debajo de su costo
- **THEN** el polo sale primero con su margen negativo, y las bolsas al final con el margen vacío

#### Scenario: Descarga con ventas sin costo
- **WHEN** se descarga en CSV esa rentabilidad
- **THEN** las bolsas salen con el margen vacío y su importe en la columna "Venta sin costo"
