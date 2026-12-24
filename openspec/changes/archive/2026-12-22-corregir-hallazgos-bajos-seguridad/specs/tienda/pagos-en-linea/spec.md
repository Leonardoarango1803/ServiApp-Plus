## MODIFIED Requirements

### Requirement: Confirmación con la pasarela
Ante una notificación de la pasarela, el sistema SHALL verificar su firma y luego consultar el estado del cobro a la pasarela, sin confiar en el contenido de la notificación. Ante el retorno del cliente, SHALL consultar a la pasarela a lo sumo una vez cada 30 segundos por cobro. Una notificación con firma inválida MUST responder 401 y no cambiar nada. Una notificación repetida MUST NOT repetir efectos.

#### Scenario: Notificación falsificada
- **WHEN** llega una notificación de pago aprobado con una firma inválida
- **THEN** el sistema responde 401 y el cobro no cambia

#### Scenario: Notificación repetida
- **WHEN** la pasarela envía dos veces la notificación de un pago aprobado
- **THEN** el cobro queda `APROBADO` una sola vez, con un solo evento de aprobación

#### Scenario: Retornos repetidos del cliente
- **WHEN** el retorno del pago de un pedido llega 20 veces en 10 segundos con el código correcto
- **THEN** el sistema consulta a la pasarela una sola vez y las 20 respuestas muestran el estado del cobro que conoce

#### Scenario: Retorno después de la espera
- **WHEN** el retorno del pago llega de nuevo 31 segundos después de la última consulta a la pasarela y el cobro sigue `PENDIENTE`
- **THEN** el sistema vuelve a consultar a la pasarela
