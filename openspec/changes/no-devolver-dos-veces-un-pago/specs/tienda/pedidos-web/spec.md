## ADDED Requirements

### Requirement: Pedido con una devolución pendiente
Mientras el cobro de un pedido tenga un reembolso pendiente, entregar el pedido, cancelarlo o renovar su reserva MUST responder 409 `REEMBOLSO_PENDIENTE` y no cambiarlo. Cuando el reembolso se confirma por el total, cancelar el pedido SHALL hacerse sin pedir otra devolución.

#### Scenario: Cancelación sin respuesta de la pasarela
- **WHEN** se cancela un pedido pagado y la pasarela no responde
- **THEN** el pedido sigue `PAGADO`, el reembolso queda pendiente y el sistema responde 409 `REEMBOLSO_PENDIENTE`

#### Scenario: Entrega con la devolución pendiente
- **WHEN** se intenta entregar ese pedido
- **THEN** el sistema responde 409 `REEMBOLSO_PENDIENTE` y no registra la venta

#### Scenario: Cancelar después de la confirmación
- **WHEN** la pasarela confirmó la devolución total y se vuelve a cancelar el pedido
- **THEN** el pedido queda `CANCELADO` y la pasarela no recibe otra solicitud
