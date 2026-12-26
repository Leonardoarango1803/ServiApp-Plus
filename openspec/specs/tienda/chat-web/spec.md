# tienda/chat-web Specification

## Purpose

Permite que el visitante de la tienda pública converse con el negocio desde la misma página, sin crear una cuenta, con las mismas protecciones antiabuso que los pedidos web.

## Requirements

### Requirement: Chat habilitado en la tienda
Un usuario con `MESA_AYUDA:CONFIGURAR` SHALL habilitar el chat web, con un texto de saludo opcional. La tienda pública SHALL indicar si el chat está disponible. El chat está disponible solo con la tienda publicada, el módulo `MESA_AYUDA` activo y el chat habilitado. Si no, sus rutas responden 404 `CHAT_NO_DISPONIBLE`.

#### Scenario: Chat deshabilitado
- **WHEN** un visitante intenta iniciar un chat en una tienda que no lo habilitó
- **THEN** el sistema responde 404 `CHAT_NO_DISPONIBLE`

### Requirement: Inicio del chat
El visitante SHALL iniciar el chat con su nombre, su primer mensaje y el captcha de la tienda. El teléfono es opcional. La respuesta MUST traer un token de conversación, que se guarda solo como hash y es la única forma de seguir esa conversación. Iniciar con el mismo `Idempotency-Key` sigue la regla de "Repetición del inicio del chat".

#### Scenario: Visitante inicia el chat
- **WHEN** un visitante escribe "¿Hacen delivery a Surco?" con su nombre y un captcha válido
- **THEN** se crea una conversación del canal `CHAT_WEB` en la bandeja y el visitante recibe su token

### Requirement: Mensajes del chat
Con su token, el visitante SHALL enviar mensajes de texto de hasta 1000 caracteres y consultar los mensajes nuevos desde el último que recibió. La consulta MUST devolver los mensajes del visitante y las respuestas de la tienda, pero no las notas internas ni el nombre del usuario que atendió. Un token inválido responde 404.

#### Scenario: El visitante ve la respuesta
- **WHEN** la tienda responde "Sí, el envío a Surco cuesta S/ 8" y el visitante consulta sus mensajes nuevos
- **THEN** recibe esa respuesta, sin las notas internas de la conversación

### Requirement: Protección del chat
El chat SHALL aplicar:
- captcha al iniciarlo;
- límites por IP para iniciar conversaciones y para enviar mensajes;
- un límite de mensajes por conversación y minuto;
- el bloqueo de teléfonos de la tienda web.

Pasado un límite, el sistema responde 429 `DEMASIADAS_SOLICITUDES` con `Retry-After`. La IP se guarda solo como hash.

#### Scenario: Ráfaga de mensajes
- **WHEN** un visitante envía 30 mensajes en un minuto por la misma conversación
- **THEN** los que pasan el límite reciben 429 `DEMASIADAS_SOLICITUDES`

### Requirement: Vigencia del token del chat
El token del chat SHALL vencer después de 30 días sin actividad. Con el token vencido, el visitante inicia un chat nuevo. La conversación anterior sigue en la bandeja.

#### Scenario: Token vencido
- **WHEN** un visitante usa un token sin actividad hace 31 días
- **THEN** el sistema responde 404 y el visitante puede iniciar otro chat

### Requirement: Repetición del inicio del chat
Repetir el inicio con el mismo `Idempotency-Key` SHALL devolver la misma conversación con un token nuevo solo al visitante que la creó: dentro de los 10 minutos desde su creación, desde la misma IP y con el mismo nombre, teléfono y primer mensaje. Si no se cumple, el sistema MUST responder 409 `CONFLICTO` sin datos de la conversación ni token. Para comparar, el sistema MUST guardar solo un hash de esos datos.

#### Scenario: Reintento del mismo visitante
- **WHEN** el visitante no recibe la respuesta y reenvía, un minuto después y desde la misma IP, el mismo nombre, teléfono y mensaje con la misma clave
- **THEN** recibe la misma conversación con un token nuevo, y el token anterior deja de servir

#### Scenario: Otra persona presenta la clave
- **WHEN** alguien presenta la clave de un chat ajeno desde otra IP, o con otro nombre, teléfono o primer mensaje
- **THEN** el sistema responde 409 `CONFLICTO` sin el historial ni un token, y el token del visitante sigue sirviendo

#### Scenario: Repetición tardía
- **WHEN** se repite la clave once minutos después de crear el chat, con los mismos datos y desde la misma IP
- **THEN** el sistema responde 409 `CONFLICTO` y el visitante sigue con el token que ya tiene

### Requirement: Teléfono del visitante sin verificar
El teléfono que escribe el visitante al iniciar el chat SHALL guardarse como teléfono sin verificar de un contacto propio del chat. Ese teléfono MUST NOT ligar el chat a otro contacto ni a un cliente de VENTAS, ni cerrar o reemplazar una conversación de otro contacto.

#### Scenario: Teléfono de un cliente que ya escribió
- **WHEN** un visitante inicia un chat con el teléfono +51987111222, que ya es de un contacto con una conversación de WhatsApp abierta
- **THEN** el chat queda en un contacto nuevo con ese teléfono sin verificar, y la conversación de WhatsApp del otro contacto sigue abierta y sin cambios

#### Scenario: WhatsApp después de un chat
- **WHEN** un visitante inicia un chat con el teléfono +51987333444, que no tenía contacto, y luego llega un mensaje de WhatsApp desde ese número
- **THEN** el mensaje de WhatsApp queda en un contacto propio de ese número, no en el contacto del chat
