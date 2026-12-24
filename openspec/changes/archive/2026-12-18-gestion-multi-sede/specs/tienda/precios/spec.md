# Spec Delta

## ADDED Requirements

### Requirement: Precio propio de una sede
Un usuario con PRECIOS:CAMBIAR y acceso a una sede SHALL fijar, cambiar y quitar el precio de un producto o variante para esa sede. El precio de sede MUST ser mayor que cero. Sin precio de sede, en esa sede rige el precio base de la empresa. Un usuario con PRECIOS:VER SHALL consultar los precios de sede de un producto.

#### Scenario: Precio en el local del aeropuerto
- **WHEN** se fija el precio de "MART-01" en 32.00 para la sede "AEROPUERTO", con precio base 28.00
- **THEN** "MART-01" vale 32.00 en "AEROPUERTO" y 28.00 en las demás sedes

#### Scenario: Se quita el precio de sede
- **WHEN** se quita el precio de "MART-01" en "AEROPUERTO"
- **THEN** "MART-01" vuelve a valer el precio base en "AEROPUERTO"

### Requirement: Historial del precio de sede
Todo cambio del precio de un producto en una sede, incluido fijarlo y quitarlo, SHALL quedar en el historial del producto con la sede, el precio anterior y el nuevo (vacío al quitarlo), origen, motivo, usuario y fecha. El historial SHALL poder filtrarse por sede.

#### Scenario: Historial con sede
- **WHEN** se consulta el historial de "MART-01" filtrando por "AEROPUERTO"
- **THEN** aparecen solo los cambios del precio de esa sede, con origen y usuario

### Requirement: Programación y lotes por sede
Un cambio de precio programado y un cambio de precio en lote MAY indicar una sede; en ese caso SHALL aplicarse al precio de esa sede, partiendo del precio vigente en ella, en vez del precio base. Sin sede, se aplican al precio base como hasta ahora y no tocan los precios de sede.

#### Scenario: Subida solo en una sede
- **WHEN** se aplica un lote de +10 % a la categoría "Herramientas" para la sede "AEROPUERTO"
- **THEN** los productos de esa categoría quedan con precio de sede 10 % sobre su precio vigente en "AEROPUERTO" y su precio base no cambia

### Requirement: Precio vigente en una sede
Donde el sistema usa el precio de un producto para una sede SHALL usar el precio de esa sede si existe y, si no, el precio base: el precio propuesto en una venta detallada, el cálculo de promociones de esa sede, la tienda web según la sede de la opción de entrega elegida, los márgenes por sede y la rentabilidad por sede. Un pedido web y su venta MUST conservar el precio guardado en el pedido.

#### Scenario: Promoción sobre precio de sede
- **WHEN** una promoción de 10 % rige en "AEROPUERTO" para "MART-01" con precio de sede 32.00
- **THEN** la venta en "AEROPUERTO" aplica 28.80

#### Scenario: Tienda web con recojo en una sede
- **WHEN** un cliente de la tienda web elige recoger en "AEROPUERTO"
- **THEN** ve y paga el precio de "AEROPUERTO" para "MART-01"

### Requirement: Margen bajo por sede
La consulta de productos con margen bajo SHALL aceptar `sedeId` y, con él, calcular el margen real con el precio vigente en esa sede.

#### Scenario: Margen en una sede
- **WHEN** se consultan los productos con margen bajo de "AEROPUERTO"
- **THEN** cada producto se evalúa con su precio en "AEROPUERTO"
