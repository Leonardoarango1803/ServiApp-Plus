# Spec Delta

## ADDED Requirements

### Requirement: Venta de un pedido web
Al entregarse un pedido web, el sistema SHALL registrar una venta detallada con origen `WEB` y el número del pedido. Esa venta MUST usar los precios, descuentos, promociones y cupón guardados en el pedido, sin recalcularlos con los precios del día. La venta de un pedido sigue las reglas de cualquier venta detallada en cuanto a stock, caja y anulación.

#### Scenario: Precio cambiado después del pedido
- **WHEN** la gaseosa costaba 5.50 al registrar el pedido y vale 6.00 el día de la entrega
- **THEN** la venta del pedido se registra a 5.50

### Requirement: Cargo de envío en la venta
La venta de un pedido web SHALL poder llevar un cargo de envío (≥ 0), que forma parte del total: total = subtotal − descuentos de línea − descuento del cupón + cargo de envío. El cargo de envío MUST mostrarse aparte en la venta y MUST incluirse en los pagos y en la caja. MUST NOT contarse como venta de productos en los reportes por producto, en la rentabilidad ni en el prorrateo del cupón.

#### Scenario: Venta con cargo de envío
- **WHEN** se entrega un pedido de 3 gaseosas de 5.50 con envío 8.00
- **THEN** la venta tiene subtotal 16.50, cargo de envío 8.00, total 24.50, origen `WEB` y el número del pedido

#### Scenario: Envío fuera de los reportes por producto
- **WHEN** se consulta el reporte de ventas por producto del día de esa venta
- **THEN** las gaseosas suman 16.50 y el cargo de envío no aparece como producto

#### Scenario: Anulación de la venta de un pedido
- **WHEN** se anula la venta de un pedido entregado
- **THEN** el stock vuelve al almacén, el cupón se libera y el pedido muestra que su venta fue anulada
