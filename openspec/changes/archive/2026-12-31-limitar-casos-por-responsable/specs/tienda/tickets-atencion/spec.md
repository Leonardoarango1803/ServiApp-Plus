## ADDED Requirements

### Requirement: Acceso a un ticket
Abrir, comentar o cambiar un ticket SHALL permitirse a su responsable y a quien tiene `MESA_AYUDA:SUPERVISAR`, y a cualquiera que atienda si no tiene responsable. A los demás MUST responder 403 `TICKET_DE_OTRO_USUARIO` sin cambiar nada, aunque lo hayan creado.

#### Scenario: Ticket de otra persona
- **WHEN** Luis, con solo `MESA_AYUDA:ATENDER`, abre, comenta o resuelve por su id un ticket de Carmen
- **THEN** el sistema responde 403 `TICKET_DE_OTRO_USUARIO` y el ticket no cambia

#### Scenario: Ticket sin responsable
- **WHEN** Luis comenta un ticket sin responsable
- **THEN** el comentario queda en el historial y el ticket sigue sin responsable

### Requirement: Tomar y pasar un ticket
Quien puede cambiar un ticket SHALL poder tomarlo, pasarlo a otro usuario que atienda o dejarlo sin responsable. Cada cambio queda en el historial. Quien pasa un ticket sin tener `MESA_AYUDA:SUPERVISAR` MUST perder el acceso a él.

#### Scenario: Pasar un ticket
- **WHEN** Luis pasa su ticket a Carmen
- **THEN** el ticket sale de la lista de Luis, aparece en la de Carmen y el historial registra que lo pasó Luis

#### Scenario: Dos personas toman el mismo ticket
- **WHEN** Luis y Carmen toman a la vez un ticket sin responsable
- **THEN** uno queda como responsable y el otro recibe 403 `TICKET_DE_OTRO_USUARIO`

### Requirement: Ticket desde una conversación de otra persona
Crear un ticket desde una conversación MUST exigir poder verla. Si está asignada a otra persona, un usuario sin `MESA_AYUDA:SUPERVISAR` recibe 403 `CONVERSACION_DE_OTRO_USUARIO` y no se crea el ticket.

#### Scenario: Conversación ajena
- **WHEN** Luis crea un ticket con el id de una conversación asignada a Carmen
- **THEN** el sistema responde 403 sin datos del contacto y no se crea el ticket

## MODIFIED Requirements

### Requirement: Avisos de tickets
Los tickets abiertos (`NUEVO`, `EN_PROCESO` o `EN_ESPERA`) con plazo de resolución SHALL aparecer en la bandeja de avisos como fuente `TICKET_ATENCION`, desde el día en que vencen y mientras sigan abiertos. El aviso MUST llegar solo a su responsable y a quien tiene `MESA_AYUDA:SUPERVISAR`; el de un ticket sin responsable, a todos los que atienden. Cada aviso muestra el número, el asunto y el contacto.

#### Scenario: Ticket vencido en la bandeja
- **WHEN** un ticket `EN_PROCESO` pasó su plazo de resolución
- **THEN** la bandeja de avisos muestra el aviso `TICKET_ATENCION` vencido con el número y el asunto

#### Scenario: Ticket vencido de otra persona
- **WHEN** vence un ticket de Carmen, y Luis, que solo tiene `MESA_AYUDA:ATENDER`, abre su bandeja de avisos
- **THEN** Luis no ve el aviso, y Carmen y la supervisora sí

#### Scenario: Resumen diario
- **WHEN** se envía el resumen diario a Luis con un ticket vencido de Carmen y otro sin responsable
- **THEN** el resumen incluye solo el ticket sin responsable

### Requirement: Consulta de tickets
Un usuario con `MESA_AYUDA:ATENDER` SHALL listar los tickets a su cargo y los que no tienen responsable. Con `MESA_AYUDA:SUPERVISAR` lista todos. Se filtran por estado, categoría, prioridad, responsable, contacto, vencidos y texto. Los vencidos se muestran primero.

#### Scenario: Mis tickets vencidos
- **WHEN** un usuario filtra sus tickets vencidos
- **THEN** ve solo los tickets abiertos a su cargo con algún plazo vencido

#### Scenario: Agente sin supervisión
- **WHEN** hay un ticket de Luis, uno de Carmen y uno sin responsable, y Luis, con solo `MESA_AYUDA:ATENDER`, consulta la lista
- **THEN** ve el suyo y el que no tiene responsable

#### Scenario: Filtro por otra persona
- **WHEN** Luis filtra por la responsable Carmen
- **THEN** la lista sale vacía

#### Scenario: Supervisora
- **WHEN** una usuaria con `MESA_AYUDA:SUPERVISAR` consulta la lista
- **THEN** ve los tres tickets
