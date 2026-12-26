## ADDED Requirements

### Requirement: Teléfono del visitante sin verificar
El teléfono que escribe el visitante al iniciar el chat SHALL guardarse como teléfono sin verificar de un contacto propio del chat. Ese teléfono MUST NOT ligar el chat a otro contacto ni a un cliente de VENTAS, ni cerrar o reemplazar una conversación de otro contacto.

#### Scenario: Teléfono de un cliente que ya escribió
- **WHEN** un visitante inicia un chat con el teléfono +51987111222, que ya es de un contacto con una conversación de WhatsApp abierta
- **THEN** el chat queda en un contacto nuevo con ese teléfono sin verificar, y la conversación de WhatsApp del otro contacto sigue abierta y sin cambios

#### Scenario: WhatsApp después de un chat
- **WHEN** un visitante inicia un chat con el teléfono +51987333444, que no tenía contacto, y luego llega un mensaje de WhatsApp desde ese número
- **THEN** el mensaje de WhatsApp queda en un contacto propio de ese número, no en el contacto del chat
