# Spec Delta

## ADDED Requirements

### Requirement: Canal de la venta
Toda venta detallada SHALL guardar su canal: `MOSTRADOR` para las ventas registradas en el sistema, y el canal del pedido, `WHATSAPP` o `WEB`, para las ventas de pedidos web. Las ventas existentes MUST quedar como `MOSTRADOR`. El resumen de ventas SHALL poder filtrarse y agruparse por canal.

#### Scenario: Resumen por canal
- **WHEN** en el día hubo ventas de mostrador por 500.00, de pedidos por WhatsApp por 120.00 y de compras en la página por 80.00
- **THEN** el resumen agrupado por canal muestra MOSTRADOR 500.00, WHATSAPP 120.00 y WEB 80.00
