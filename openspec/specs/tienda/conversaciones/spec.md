# tienda/conversaciones Specification

## Purpose

Reúne en una sola bandeja las conversaciones de todos los canales para que varias personas atiendan a los clientes con contexto: quién es el cliente, qué compró, qué pidió y qué debe.

## Requirements

### Requirement: Contactos
Cada persona que escribe SHALL ser un contacto de la empresa, identificado por su teléfono en WhatsApp o por su conversación en el chat web, con su nombre. Un mismo teléfono verificado, el de WhatsApp, MUST ser un solo contacto. El teléfono que escribe un visitante del chat web no está verificado y no identifica al contacto.

#### Scenario: Mismo cliente por dos canales
- **WHEN** un cliente escribe por WhatsApp desde +51987111222 y luego inicia un chat web con ese teléfono
- **THEN** el chat queda en un contacto propio con ese teléfono sin verificar, y su ficha sugiere el contacto de WhatsApp

### Requirement: Vínculo del contacto con un cliente
Un contacto SHALL vincularse automáticamente al cliente de VENTAS que tenga su mismo teléfono, si hay uno solo. Un usuario con `MESA_AYUDA:ATENDER` SHALL vincularlo a mano con otro cliente, desvincularlo o crear el cliente desde el contacto.

#### Scenario: Vínculo por teléfono
- **WHEN** escribe un número que pertenece a un solo cliente registrado
- **THEN** el contacto queda vinculado a ese cliente

#### Scenario: Teléfono repetido
- **WHEN** el número pertenece a dos clientes
- **THEN** el contacto queda sin vincular, para que lo vincule un usuario

### Requirement: Ficha del contacto
La ficha del contacto SHALL mostrar sus conversaciones y los tickets que el usuario puede ver, y, según los módulos activos:
- del cliente vinculado: sus últimas ventas y su saldo por cobrar;
- de su teléfono: sus pedidos web con su estado.

#### Scenario: Ficha con pedido y deuda
- **WHEN** se abre la ficha de un contacto vinculado a un cliente con saldo de 120.00 y un pedido web `PENDIENTE`
- **THEN** la ficha muestra el saldo de 120.00 y el pedido con su estado

#### Scenario: Tickets de otra persona en la ficha
- **WHEN** Luis, con solo `MESA_AYUDA:ATENDER`, abre la ficha de un contacto con un ticket suyo y otro de Carmen
- **THEN** la ficha muestra solo el ticket de Luis

### Requirement: Pedido mencionado en un mensaje
Cuando un mensaje entrante menciona un número de pedido web de la empresa (`WEB-` seguido de 6 dígitos), el sistema SHALL vincular la conversación con ese pedido. Un número que no existe MUST NOT vincular nada.

#### Scenario: Pedido enviado por WhatsApp
- **WHEN** llega "Hola, quiero hacer el pedido WEB-000123" y ese pedido existe
- **THEN** la conversación queda vinculada al pedido WEB-000123

### Requirement: Conversaciones y sus estados
Una conversación SHALL estar en uno de estos estados:
- `ABIERTA`: espera respuesta de la tienda;
- `PENDIENTE`: espera respuesta del cliente;
- `RESUELTA`.

Cada contacto MUST tener a lo sumo una conversación no resuelta por canal. Un mensaje del cliente vuelve la conversación a `ABIERTA`. Si su conversación está resuelta, el mensaje abre una nueva.

#### Scenario: Cliente vuelve a escribir
- **WHEN** un cliente con una conversación `RESUELTA` escribe de nuevo
- **THEN** se abre una conversación nueva `ABIERTA`, y la anterior queda en su historial

### Requirement: Cierre automático
Una conversación `PENDIENTE` sin mensajes del cliente durante los días que configure la empresa SHALL pasar sola a `RESUELTA` y registrar el cierre como automático. Son de 1 a 30 días, 3 por defecto.

#### Scenario: Cliente que no contesta
- **WHEN** una conversación lleva 3 días `PENDIENTE` sin respuesta del cliente
- **THEN** queda `RESUELTA` con cierre automático

### Requirement: Bandeja de conversaciones
Un usuario con `MESA_AYUDA:ATENDER` SHALL ver las conversaciones sin asignar y las suyas. Con `MESA_AYUDA:SUPERVISAR` ve todas. La bandeja muestra primero las más antiguas sin respuesta. Se filtra por estado, canal, responsable, etiqueta y texto, y se pueden pedir solo los cambios desde un momento dado.

#### Scenario: Agente sin supervisión
- **WHEN** un usuario con solo `MESA_AYUDA:ATENDER` consulta la bandeja
- **THEN** ve las conversaciones sin asignar y las asignadas a él, pero no las de otros

### Requirement: Asignación
Un usuario con `MESA_AYUDA:ATENDER` SHALL tomar una conversación sin asignar. Un usuario con `MESA_AYUDA:SUPERVISAR` SHALL asignarla o reasignarla a cualquier usuario con `MESA_AYUDA:ATENDER`. Tomar una conversación ya asignada MUST responder 409 `CONVERSACION_ASIGNADA`. Cada asignación queda en el historial.

#### Scenario: Dos usuarios toman la misma conversación
- **WHEN** dos usuarios toman a la vez la misma conversación sin asignar
- **THEN** uno la toma y el otro recibe 409 `CONVERSACION_ASIGNADA`

### Requirement: Responder
El responsable SHALL responder la conversación con texto de hasta 4096 caracteres o con un adjunto. Un supervisor también puede responder. Responder una conversación sin asignar la asigna a quien responde. Cada mensaje saliente MUST registrar quién lo envió y su estado: `PENDIENTE`, `ENVIADO`, `ENTREGADO`, `LEIDO` o `FALLIDO`. Un mensaje `FALLIDO` SHALL poder reintentarse.

#### Scenario: Envío fallido
- **WHEN** WhatsApp rechaza un mensaje saliente
- **THEN** el mensaje queda `FALLIDO` con el error, y el usuario puede reintentarlo

### Requirement: Adjuntos
Los adjuntos entrantes (imagen, audio, documento) SHALL guardarse con su tipo detectado por el contenido, hasta 16 MB cada uno. Para enviar se admiten imágenes JPEG o PNG de hasta 5 MB y documentos PDF de hasta 10 MB; otro tipo o tamaño responde 400. Solo los usuarios de la mesa de ayuda MUST poder descargar los adjuntos.

#### Scenario: Cliente envía la foto de un producto dañado
- **WHEN** un cliente envía una foto JPEG de 2 MB por WhatsApp
- **THEN** la foto queda en la conversación y un usuario con `MESA_AYUDA:ATENDER` la puede descargar

### Requirement: Notas internas y etiquetas
Un usuario con `MESA_AYUDA:ATENDER` SHALL agregar notas internas a una conversación, que nunca se envían al cliente, y ponerle o quitarle etiquetas. Las etiquetas las configura un usuario con `MESA_AYUDA:CONFIGURAR`.

#### Scenario: Nota interna
- **WHEN** un usuario agrega la nota "Cliente frecuente, ofrecer descuento"
- **THEN** la nota aparece en la conversación para los usuarios y no se envía al cliente

### Requirement: Respuestas rápidas
Un usuario con `MESA_AYUDA:CONFIGURAR` SHALL crear respuestas rápidas con un atajo único y un texto con estas variables: `{nombre}` (nombre del contacto), `{tienda}` (nombre de la tienda) y `{pedido}` (pedido vinculado). Al usarla, el sistema reemplaza las variables. Si una variable no tiene valor, responde 422 `VARIABLE_SIN_VALOR` con la variable.

#### Scenario: Respuesta rápida con variables
- **WHEN** se usa la respuesta "/gracias" con el texto "Gracias {nombre}, tu pedido {pedido} va en camino" en la conversación de Ana con el pedido WEB-000123
- **THEN** se envía "Gracias Ana, tu pedido WEB-000123 va en camino"

### Requirement: Historial de la conversación
La conversación SHALL registrar en su historial, con fecha y usuario:
- los cambios de estado;
- las asignaciones;
- las etiquetas;
- los vínculos con un cliente o un pedido;
- los mensajes automáticos.

#### Scenario: Historial de reasignación
- **WHEN** un supervisor reasigna una conversación de Luis a Carmen
- **THEN** el historial registra la reasignación con el supervisor y la fecha

### Requirement: Anonimización de un contacto
Un usuario con `MESA_AYUDA:SUPERVISAR` SHALL anonimizar un contacto a pedido del titular de los datos. Su nombre, su teléfono, el texto de sus mensajes y sus adjuntos MUST borrarse de forma irreversible. Se conservan las fechas, los canales, los estados y las métricas. Un contacto anonimizado MUST NOT volver a vincularse por teléfono.

#### Scenario: Pedido de supresión de datos
- **WHEN** un supervisor anonimiza al contacto +51987111222
- **THEN** sus mensajes y adjuntos se borran, y las métricas del período no cambian

### Requirement: Descarga acotada de adjuntos entrantes
La descarga de un adjunto entrante desde el proveedor SHALL usar un tiempo de espera de 10 segundos para conectar y de 30 segundos sin recibir datos. El sistema MUST dejar de leerla al pasar de 16 MB, aunque el proveedor no informe el tamaño, y tratarla como hoy trata un adjunto de más de 16 MB.

#### Scenario: Documento de 80 MB
- **WHEN** un cliente envía por WhatsApp un documento de 80 MB
- **THEN** el sistema deja de leerlo al pasar los 16 MB, no lo guarda y el mensaje queda en la conversación como cuando un adjunto pasa el tope

#### Scenario: Proveedor que no responde
- **WHEN** la descarga de un adjunto no recibe datos en 30 segundos
- **THEN** el sistema la corta y la trata como una descarga fallida

### Requirement: Teléfono sin verificar en la ficha
La ficha del contacto y el resumen de sus conversaciones SHALL mostrar el teléfono sin verificar, marcado como tal. Si hay un contacto con ese teléfono verificado, o clientes de VENTAS con ese teléfono, la ficha MUST sugerirlos para que un usuario con `MESA_AYUDA:ATENDER` decida. Los pedidos web de la ficha MUST salir solo del teléfono verificado.

#### Scenario: Ficha de un chat con teléfono ajeno
- **WHEN** se abre la ficha del contacto de un chat con el teléfono sin verificar +51987111222, que es de un cliente con un pedido web
- **THEN** la ficha muestra el teléfono como sin verificar, sugiere el contacto y el cliente de ese teléfono, y no muestra el pedido web

### Requirement: Tickets de una conversación
El detalle de una conversación SHALL mostrar solo los tickets vinculados que el usuario puede ver.

#### Scenario: Ticket pasado a otra persona
- **WHEN** Luis creó un ticket desde su conversación, lo pasó a Carmen y vuelve a abrir la conversación
- **THEN** el detalle no muestra ese ticket

### Requirement: Minutos de espera de una conversación
Un usuario con `MESA_AYUDA:CONFIGURAR` SHALL definir desde cuántos minutos sin respuesta se destaca una conversación, entre 1 y 1440. El valor inicial es 30. La bandeja de conversaciones SHALL entregarlo a quien atiende.

#### Scenario: Valor inicial
- **WHEN** un agente consulta la bandeja de una empresa que no cambió el valor
- **THEN** la respuesta indica 30 minutos

#### Scenario: Fuera de rango
- **WHEN** se configura 0 minutos
- **THEN** el sistema responde 400 y conserva el valor anterior

### Requirement: Ventas de otra sede en la ficha del contacto
Las últimas ventas y el saldo por cobrar del cliente vinculado SHALL mostrar solo los de las sedes del usuario.

#### Scenario: Cliente que compra en dos tiendas
- **WHEN** el cliente tiene ventas en CENTRO y NORTE, y un usuario de NORTE abre la ficha del contacto
- **THEN** ve solo las últimas ventas de NORTE y lo que el cliente debe en NORTE
