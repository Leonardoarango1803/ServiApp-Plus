## ADDED Requirements

### Requirement: Comprobantes de un cambio
Al cambiar un producto de una venta con comprobante vigente, el sistema SHALL emitir una nota de crédito por devolución de lo que vuelve y un comprobante nuevo, del mismo tipo que el original, por el total de lo entregado, aunque no haya diferencia de precio. Si la venta no tiene comprobante, el cambio MUST NOT emitir ninguno.

#### Scenario: Cambio de talla con boleta
- **WHEN** se cambia por otra talla un polo de 40.00 de la boleta B001-42
- **THEN** se emite una nota de crédito de 40.00 referida a B001-42 y una boleta nueva de 40.00 con el polo entregado

#### Scenario: Diferencia pagada por el cliente
- **WHEN** se cambia un polo de 30.00 de una factura por una camisa de 55.00
- **THEN** se emite una nota de crédito de 30.00 y una factura nueva de 55.00 al mismo cliente

#### Scenario: Venta sin comprobante
- **WHEN** se cambia un producto de una venta que no pidió comprobante
- **THEN** el cambio se registra sin nota de crédito ni comprobante nuevo
