## MODIFIED Requirements

### Requirement: Reembolsos
Un usuario con `PAGOS_EN_LINEA:REEMBOLSAR` SHALL reembolsar un cobro aprobado, total o parcialmente, con un motivo. La suma de reembolsos MUST NOT superar el monto cobrado. Si la pasarela admite reembolsos, el sistema MUST anotarlo como `PENDIENTE` antes de pedirlo a la pasarela y registrar después su resultado. Si no los admite, se registra como reembolso manual, con la referencia de la devolución. Un cobro SHALL tener a lo sumo un reembolso pendiente; mientras exista, otro MUST responder 409 `REEMBOLSO_PENDIENTE` sin llamar a la pasarela.

#### Scenario: Reembolso parcial
- **WHEN** se reembolsan 20.00 de un cobro aprobado de 69.20 por una talla faltante
- **THEN** el cobro queda `REEMBOLSADO_PARCIAL` con 49.20 neto

#### Scenario: Reembolso excesivo
- **WHEN** se intenta reembolsar 80.00 de un cobro de 69.20
- **THEN** el sistema responde 422 `REEMBOLSO_EXCEDIDO`

#### Scenario: La pasarela no responde
- **WHEN** la pasarela no responde a tiempo un reembolso
- **THEN** el sistema responde 409 `REEMBOLSO_PENDIENTE`, el reembolso queda anotado como `PENDIENTE` y el cobro no cambia

#### Scenario: Dos reembolsos a la vez
- **WHEN** dos personas reembolsan el mismo cobro al mismo tiempo
- **THEN** la pasarela recibe una sola solicitud y la otra persona recibe 409 `REEMBOLSO_PENDIENTE` o 422, según si el primero ya terminó

## ADDED Requirements

### Requirement: Resolución de reembolsos pendientes
El sistema SHALL preguntar a la pasarela cada minuto por los reembolsos pendientes de más de un minuto y cerrarlos con su respuesta. MUST NOT volver a pedir la devolución. Si la pasarela responde que no existe, SHALL cerrarlo como `RECHAZADO` solo cuando pasaron 10 minutos desde que se pidió. A los 10 minutos, un reembolso pendiente SHALL aparecer en los avisos y poder cerrarse a mano con `PAGOS_EN_LINEA:REEMBOLSAR`, con la referencia si se devolvió o el motivo si no. Antes de cerrarlo a mano el sistema MUST preguntar a la pasarela, y lo que ella informe MUST prevalecer; si no responde, MUST NOT cerrarse como no devuelto. Mientras una cuenta tenga reembolsos pendientes, el sistema MUST NOT permitir eliminarla ni cambiar sus credenciales o su ambiente. El historial del cobro MUST mostrar quién lo cerró.

#### Scenario: La pasarela confirma después
- **WHEN** la pasarela hizo la devolución pero respondió tarde
- **THEN** el sistema lo confirma en una revisión posterior y el cobro queda `REEMBOLSADO` una sola vez

#### Scenario: Servidor apagado durante la devolución
- **WHEN** el servidor se apaga después de pedir la devolución y antes de guardar la respuesta
- **THEN** al volver, el reembolso sigue `PENDIENTE` y se resuelve preguntando a la pasarela

#### Scenario: Cierre a mano
- **WHEN** la pasarela no permite preguntar y una persona con permiso confirma la devolución con su número de operación
- **THEN** el reembolso queda `EXITOSO`, el cobro se ajusta y el historial muestra quién lo cerró

#### Scenario: Pasarela caída al cerrar a mano
- **WHEN** una persona marca «no se devolvió» y la pasarela no responde
- **THEN** el sistema responde 503 `PASARELA_NO_DISPONIBLE` y el reembolso sigue `PENDIENTE`

#### Scenario: Cambio de credenciales con un reembolso pendiente
- **WHEN** se cambian las credenciales o el ambiente de una cuenta con un reembolso pendiente
- **THEN** el sistema responde 409 `REEMBOLSO_PENDIENTE` y la cuenta no cambia

#### Scenario: Cierre a mano antes de tiempo
- **WHEN** se intenta cerrar a mano un reembolso pedido hace 3 minutos
- **THEN** el sistema responde 409 y no lo cambia
