# Spec Delta

## ADDED Requirements

### Requirement: Promociones y cupones por canal
Una promoción o un cupón SHALL poder limitarse a uno o más canales: `MOSTRADOR`, `WHATSAPP` o `WEB`. Sin canales, rige en todos. Una promoción o un cupón MUST regir solo si el canal de la venta, del pedido o del cálculo está entre sus canales. El cálculo de la tienda web MUST usar el canal elegido o, si aún no se eligió, el primero habilitado en la tienda.

#### Scenario: Oferta solo por WhatsApp
- **WHEN** la promoción "Martes WhatsApp" da 20 % en "Polos" solo en el canal `WHATSAPP` y un cliente compra un polo en el mostrador
- **THEN** la línea no tiene esa promoción

#### Scenario: Cupón solo web
- **WHEN** el cupón "WEB10" rige solo en `WEB` y se usa en un pedido por WhatsApp
- **THEN** el cupón no aplica, con el motivo `CANAL`

### Requirement: Promoción de precio de oferta
Una promoción `PRECIO_OFERTA` SHALL fijar un precio por unidad mayor que 0. Si ese precio no es menor que el precio base, la promoción no se aplica. El descuento MUST ser (precio base − precio de oferta) × cantidad. Compite con las demás promociones por el mayor descuento.

#### Scenario: Polo a 29.90
- **WHEN** rige un precio de oferta de 29.90 en el polo de 40.00 y se venden 2
- **THEN** la línea tiene un descuento de 20.20 y suma 59.80

### Requirement: Horario de una promoción
Una promoción SHALL poder tener un horario, con hora de inicio y de fin en hora de Lima, dentro de cada día de su vigencia. Fuera del horario MUST NOT regir. La hora de fin MUST ser mayor que la de inicio.

#### Scenario: Oferta de mediodía
- **WHEN** una promoción rige de 12:00 a 14:00 y la venta es a las 14:05
- **THEN** la línea no tiene esa promoción

### Requirement: Cupo de unidades de una oferta
Una promoción SHALL poder tener un cupo total de unidades. Las unidades con la promoción se descuentan del cupo:
- al registrar la venta;
- al registrar un pedido web, que guarda su precio de oferta.

El cupo se libera si la venta se anula o si el pedido se cancela, vence o expira. Cuando el cupo se agota, la promoción MUST dejar de aplicarse. Si una línea pide más unidades que el cupo restante, solo las del cupo reciben la promoción.

#### Scenario: Cupo que se agota
- **WHEN** una oferta relámpago tiene cupo de 50 polos, quedan 2 y un pedido web lleva 3 polos
- **THEN** 2 polos llevan el precio de oferta y 1 el precio normal, y el cupo queda en 0

#### Scenario: Pedido cancelado
- **WHEN** se cancela un pedido que consumió 3 unidades del cupo
- **THEN** el cupo restante sube en 3

### Requirement: Máximo por pedido en una oferta
Una promoción SHALL poder limitar las unidades con la promoción por venta o pedido. Las unidades por encima del máximo MUST cobrarse al precio normal.

#### Scenario: Máximo de 2 por cliente
- **WHEN** una oferta tiene máximo 2 por pedido y un pedido lleva 5 unidades
- **THEN** 2 unidades llevan la oferta y 3 el precio normal
