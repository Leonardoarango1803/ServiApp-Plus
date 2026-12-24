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
Los tickets abiertos (`NUEVO`, `EN_PROCESO` o `EN_ESPERA`) con plazo de resolución SHALL aparecer en la bandeja de avisos como fuente `TICKET_ATENCION`, para los usuarios con `MESA_AYUDA:ATENDER`, desde el día en que vencen y mientras sigan abiertos. Cada aviso muestra el número, el asunto y el contacto.

#### Scenario: Ticket vencido en la bandeja
- **WHEN** un ticket `EN_PROCESO` pasó su plazo de resolución
- **THEN** la bandeja de avisos muestra el aviso `TICKET_ATENCION` vencido con el número y el asunto

### Requirement: Historial y comentarios del ticket
El ticket SHALL registrar, con fecha y usuario, sus cambios de estado, de prioridad y de responsable, y los comentarios internos. Los comentarios nunca se envían al cliente.

#### Scenario: Cambio de responsable
- **WHEN** se cambia el responsable del ticket de Luis a Carmen
- **THEN** el historial del ticket registra el cambio con el usuario y la fecha

### Requirement: Consulta de tickets
Un usuario con `MESA_AYUDA:ATENDER` SHALL listar los tickets y filtrarlos por estado, categoría, prioridad, responsable, contacto, vencidos y texto. Los vencidos se muestran primero.

#### Scenario: Mis tickets vencidos
- **WHEN** un usuario filtra sus tickets vencidos
- **THEN** ve solo los tickets abiertos a su cargo con algún plazo vencido
