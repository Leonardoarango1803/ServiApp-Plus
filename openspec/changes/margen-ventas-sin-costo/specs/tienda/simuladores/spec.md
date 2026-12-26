# tienda/simuladores (delta)

## ADDED Requirements

### Requirement: Margen por canal con el cupo agotado
Cuando una promoción simulada agota su cupo, el margen de cada canal SHALL sumar solo los productos con costo, igual que el total. El descuento MUST reducirse en la misma proporción en todos los productos y canales. Un canal donde ningún producto tiene costo MUST quedar sin margen. En una promoción que vende por un solo canal, ese canal MUST dar las mismas cifras que el total.

#### Scenario: Producto sin costo en el canal
- **WHEN** se simula 10 % con cupo de 10, sin aumento, sobre 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo, todos vendidos en el mostrador
- **THEN** el margen con promoción es 160.00 en el mostrador y en el total

#### Scenario: Todos los productos con costo
- **WHEN** en esa simulación las bolsas cuestan 3.00
- **THEN** el margen con promoción es 177.50 en el mostrador y en el total
