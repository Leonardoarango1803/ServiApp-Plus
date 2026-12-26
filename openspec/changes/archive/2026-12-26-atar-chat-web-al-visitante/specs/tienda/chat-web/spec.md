## MODIFIED Requirements

### Requirement: Inicio del chat
El visitante SHALL iniciar el chat con su nombre, su primer mensaje y el captcha de la tienda. El teléfono es opcional. La respuesta MUST traer un token de conversación, que se guarda solo como hash y es la única forma de seguir esa conversación. Iniciar con el mismo `Idempotency-Key` sigue la regla de "Repetición del inicio del chat".

#### Scenario: Visitante inicia el chat
- **WHEN** un visitante escribe "¿Hacen delivery a Surco?" con su nombre y un captcha válido
- **THEN** se crea una conversación del canal `CHAT_WEB` en la bandeja y el visitante recibe su token

## ADDED Requirements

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
