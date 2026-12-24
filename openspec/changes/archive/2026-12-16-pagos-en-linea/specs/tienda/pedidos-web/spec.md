# Spec Delta

## ADDED Requirements

### Requirement: Pago en línea en el canal WEB
Con el módulo `PAGOS_EN_LINEA` activo y una cuenta de pasarela activa, la tienda SHALL ofrecer el pago en línea en el canal `WEB`, solo o junto a los medios contra entrega. Un pedido con pago en línea MUST quedar `ESPERANDO_PAGO` con una reserva de stock que vence con el cobro, sea cual sea el modo de reserva de la tienda. Un pedido `ESPERANDO_PAGO` MUST NOT confirmarse ni ajustarse.

#### Scenario: Pedido esperando el pago
- **WHEN** un visitante registra un pedido de 3 gaseosas con pago en línea en una tienda con modo `SIN_RESERVA`
- **THEN** el pedido queda `ESPERANDO_PAGO` con una reserva de 3 gaseosas que vence con el cobro

### Requirement: Pedido pagado
Al aprobarse su cobro, el pedido SHALL pasar a `PAGADO`. Su reserva pasa al plazo de reserva de la tienda, y la tienda recibe el aviso. Un pedido `PAGADO` sigue el mismo ciclo que uno confirmado: listo, entrega y cancelación. Si el cobro expira o el cliente lo abandona, el pedido MUST pasar a `EXPIRADO` y liberar la reserva.

#### Scenario: Pago aprobado
- **WHEN** se aprueba el cobro de un pedido `ESPERANDO_PAGO`
- **THEN** el pedido queda `PAGADO`, su reserva se extiende y el seguimiento lo muestra

#### Scenario: Pago no completado
- **WHEN** vencen los 30 minutos sin pago aprobado
- **THEN** el pedido queda `EXPIRADO` y su reserva se libera

### Requirement: Pago aprobado tarde
Si un cobro se aprueba cuando su pedido ya está `EXPIRADO`, el sistema SHALL intentar reservar de nuevo el stock. Si alcanza, el pedido pasa a `PAGADO`. Si no alcanza, el pedido pasa a `PAGADO_SIN_STOCK`, aparece en la bandeja de pendientes y la tienda decide si lo entrega cuando tenga stock o si lo cancela con reembolso.

#### Scenario: Pago tardío sin stock
- **WHEN** un cobro se aprueba 5 minutos después de expirar su pedido y otro cliente ya compró el último producto
- **THEN** el pedido queda `PAGADO_SIN_STOCK` y aparece en la bandeja de pendientes

### Requirement: Cancelación de un pedido pagado
Cancelar un pedido `PAGADO` o `PAGADO_SIN_STOCK` SHALL exigir `PAGOS_EN_LINEA:REEMBOLSAR` y reembolsar el cobro: por la pasarela, o como reembolso manual si la pasarela no los admite. Si la pasarela rechaza el reembolso, el pedido MUST NOT cancelarse y el sistema devuelve el error.

#### Scenario: Cancelar con reembolso
- **WHEN** la tienda cancela un pedido pagado de 69.20 con el motivo "Sin stock"
- **THEN** se reembolsan 69.20 por la pasarela, el cobro queda `REEMBOLSADO` y el pedido `CANCELADO`
