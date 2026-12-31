# tienda/tickets-atencion Specification

## Purpose

Da seguimiento a los casos que no se resuelven en una conversación, como reclamos, cambios o garantías, con un responsable y plazos medibles que avisan antes de vencer.

## Requirements

### Requirement: Creación de tickets
Un usuario con `MESA_AYUDA:ATENDER` SHALL crear un ticket desde una conversación o a mano. El ticket lleva:
- asunto y descripción;
- contacto;
- categoría y prioridad;
- responsable opcional;
- pedido web o venta opcionales.

Los tickets se numeran `TK-000001`, consecutivos por empresa. Un ticket creado desde una conversación queda vinculado a ella.

#### Scenario: Reclamo desde una conversación
- **WHEN** desde la conversación de un cliente se crea un ticket "Producto llegó dañado" de categoría RECLAMO y prioridad ALTA
- **THEN** se crea el ticket TK-000001 vinculado a la conversación y al contacto

### Requirement: Categorías y prioridades
Las categorías SHALL ser una lista configurable por la empresa (`CATEGORIA_TICKET`), con RECLAMO, CAMBIO, GARANTIA y CONSULTA de semilla. Las prioridades son `BAJA`, `MEDIA`, `ALTA` y `URGENTE`. Una categoría inactiva MUST NOT usarse en tickets nuevos.

#### Scenario: Categoría propia
- **WHEN** la empresa agrega la categoría "ENVIO_RETRASADO" y crea un ticket con ella
- **THEN** el ticket queda con esa categoría

### Requirement: Estados del ticket
Un ticket SHALL estar en uno de estos estados: `NUEVO`, `EN_PROCESO`, `EN_ESPERA` (espera al cliente o a un tercero), `RESUELTO` o `CERRADO`. Resolverlo exige una solución escrita. Un ticket `RESUELTO` se reabre a `EN_PROCESO` y pasa solo a `CERRADO` a los 7 días. Un ticket `CERRADO` MUST NOT cambiar.

#### Scenario: Resolver sin solución
- **WHEN** se intenta pasar un ticket a `RESUELTO` sin escribir la solución
- **THEN** el sistema responde 400

#### Scenario: Cierre automático del ticket
- **WHEN** un ticket lleva 7 días `RESUELTO`
- **THEN** pasa a `CERRADO`

### Requirement: Plazos de atención (SLA)
La empresa SHALL configurar, por prioridad, las horas para la primera respuesta y para la resolución.

| Prioridad | Primera respuesta | Resolución |
|---|---|---|
| `URGENTE` | 1 h | 8 h |
| `ALTA` | 4 h | 24 h |
| `MEDIA` | 8 h | 72 h |
| `BAJA` | 24 h | 168 h |

Los plazos MUST contarse en horas corridas desde la creación del ticket. Cambiar la prioridad recalcula los vencimientos desde la creación.

#### Scenario: Plazos de un ticket urgente
- **WHEN** se crea un ticket `URGENTE` a las 10:00
- **THEN** la primera respuesta vence a las 11:00 y la resolución a las 18:00

### Requirement: Pausa del plazo
El tiempo en `EN_ESPERA` SHALL pausar el plazo de resolución, que se corre por lo que duró la espera. El plazo de primera respuesta no se pausa.

#### Scenario: Espera del cliente
- **WHEN** un ticket `ALTA` pasa 10 horas `EN_ESPERA` mientras el cliente envía fotos
- **THEN** su resolución vence 10 horas más tarde que antes

### Requirement: Cumplimiento del SLA
La primera respuesta de un ticket SHALL ser el primer mensaje no automático enviado al contacto en su conversación vinculada después de crearlo, o el primer paso del ticket a `EN_PROCESO`, lo que ocurra antes. Cada ticket registra si cumplió o incumplió cada plazo. Un plazo incumplido MUST quedar incumplido aunque después se resuelva.

#### Scenario: Primera respuesta tardía
- **WHEN** un ticket `URGENTE` recibe su primera respuesta 90 minutos después de creado
- **THEN** su primera respuesta queda incumplida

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

### Requirement: Historial y comentarios del ticket
El ticket SHALL registrar, con fecha y usuario, sus cambios de estado, de prioridad y de responsable, y los comentarios internos. Los comentarios nunca se envían al cliente.

#### Scenario: Cambio de responsable
- **WHEN** se cambia el responsable del ticket de Luis a Carmen
- **THEN** el historial del ticket registra el cambio con el usuario y la fecha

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
