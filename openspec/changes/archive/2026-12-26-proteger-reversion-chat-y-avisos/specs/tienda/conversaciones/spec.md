## MODIFIED Requirements

### Requirement: Contactos
Cada persona que escribe SHALL ser un contacto de la empresa, identificado por su teléfono en WhatsApp o por su conversación en el chat web, con su nombre. Un mismo teléfono verificado, el de WhatsApp, MUST ser un solo contacto. El teléfono que escribe un visitante del chat web no está verificado y no identifica al contacto.

#### Scenario: Mismo cliente por dos canales
- **WHEN** un cliente escribe por WhatsApp desde +51987111222 y luego inicia un chat web con ese teléfono
- **THEN** el chat queda en un contacto propio con ese teléfono sin verificar, y su ficha sugiere el contacto de WhatsApp

## ADDED Requirements

### Requirement: Teléfono sin verificar en la ficha
La ficha del contacto y el resumen de sus conversaciones SHALL mostrar el teléfono sin verificar, marcado como tal. Si hay un contacto con ese teléfono verificado, o clientes de VENTAS con ese teléfono, la ficha MUST sugerirlos para que un usuario con `MESA_AYUDA:ATENDER` decida. Los pedidos web de la ficha MUST salir solo del teléfono verificado.

#### Scenario: Ficha de un chat con teléfono ajeno
- **WHEN** se abre la ficha del contacto de un chat con el teléfono sin verificar +51987111222, que es de un cliente con un pedido web
- **THEN** la ficha muestra el teléfono como sin verificar, sugiere el contacto y el cliente de ese teléfono, y no muestra el pedido web
