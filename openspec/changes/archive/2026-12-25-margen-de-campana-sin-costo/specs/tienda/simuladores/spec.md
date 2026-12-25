# tienda/simuladores (delta)

## ADDED Requirements

### Requirement: Productos sin costo en la simulación de una campaña
El margen de una campaña simulada, en total, por promoción y por canal, SHALL sumar solo los productos con costo, tanto sin promociones como con ellas. Las unidades, el descuento y la venta SHALL sumar todos los productos. Cada producto sin costo MUST aparecer marcado con `sinCosto` y sin margen. Un producto con costo y sin ventas en el período base SHALL salir con margen 0.00, y sumar cero en el total y en las promociones que lo alcanzan. Si ninguno tiene costo, el margen MUST quedar vacío.

#### Scenario: Un producto sin costo
- **WHEN** se simula una campaña de 10 % solo en polos, sin aumento, con 10 polos de 40.00 y costo 22.00, y 10 bolsas de 5.00 sin costo
- **THEN** la venta neta pasa de 450.00 a 410.00 y el margen de 180.00 a 140.00, y las bolsas salen con `sinCosto` y sin margen

#### Scenario: Margen por canal
- **WHEN** en esa campaña los polos se venden por WhatsApp y las bolsas en la tienda
- **THEN** el canal WhatsApp muestra un margen de 140.00 y el de la tienda lo muestra vacío

#### Scenario: Ningún producto con costo
- **WHEN** se simula una campaña solo con las bolsas
- **THEN** el margen y la diferencia de margen quedan vacíos
