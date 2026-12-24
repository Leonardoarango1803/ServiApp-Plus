## ADDED Requirements

### Requirement: Solicitudes mal formadas
Una solicitud con un cuerpo que no se puede interpretar, un parámetro de tipo equivocado o un parámetro, cabecera o parte obligatoria ausente SHALL responder 400 `SOLICITUD_INVALIDA` con un texto fijo. La respuesta SHALL nombrar el campo o el parámetro afectado cuando se conoce, y MUST NOT incluir el mensaje interno del intérprete, nombres de clases ni detalles del parser.

#### Scenario: Valor fuera de una lista cerrada
- **WHEN** un cliente envía un estado de pedido "ENTREGAD" que no existe
- **THEN** el sistema responde 400 `SOLICITUD_INVALIDA` sin nombres de clases ni de paquetes Java en el cuerpo

#### Scenario: JSON roto
- **WHEN** un cliente envía un cuerpo JSON sin la llave de cierre
- **THEN** el sistema responde 400 `SOLICITUD_INVALIDA` con el texto fijo y sin la posición ni el detalle del parser

#### Scenario: Parámetro de tipo equivocado
- **WHEN** un cliente envía `sedeId=abc` donde se espera un identificador
- **THEN** el sistema responde 400 `SOLICITUD_INVALIDA` y nombra el parámetro `sedeId`
