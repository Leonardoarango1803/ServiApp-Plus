## MODIFIED Requirements

### Requirement: Cancelación de un pedido pagado
Cancelar un pedido `PAGADO` o `PAGADO_SIN_STOCK`, o uno `LISTO` que se pagó en línea, SHALL exigir `PAGOS_EN_LINEA:REEMBOLSAR` y reembolsar el cobro: por la pasarela, o como reembolso manual si la pasarela no los admite. Si la pasarela rechaza el reembolso, el pedido MUST NOT cancelarse y el sistema devuelve el error.

#### Scenario: Cancelar con reembolso
- **WHEN** la tienda cancela un pedido pagado de 69.20 con el motivo "Sin stock"
- **THEN** se reembolsan 69.20 por la pasarela, el cobro queda `REEMBOLSADO` y el pedido `CANCELADO`

#### Scenario: Cancelar un pedido pagado que ya estaba listo
- **WHEN** la tienda marca listo un pedido pagado de 68.00 y después lo cancela
- **THEN** se reembolsan 68.00 y el pedido queda `CANCELADO`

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
