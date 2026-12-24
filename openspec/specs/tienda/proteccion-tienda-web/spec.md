# tienda/proteccion-tienda-web Specification

## Purpose
Protege la tienda web pública, que no pide cuenta, contra pedidos falsos, duplicados o masivos. Así la bandeja de la tienda solo recibe pedidos que vale la pena atender y la plataforma no se satura.

## Requirements

### Requirement: Límites por dirección IP
Las rutas públicas de la tienda web SHALL limitar las solicitudes por dirección IP:
- consultas al catálogo, al carrito, al seguimiento, a la cancelación y al retorno del pago: 120 por minuto;
- fotos, logos y banners: 600 por minuto;
- registros de pedido: 5 por hora;
- consultas de seguimiento con código equivocado: 10 por hora.

Los límites son parámetros globales protegidos de la plataforma. Al superarlos, el sistema MUST responder 429 `DEMASIADAS_SOLICITUDES` con la cabecera `Retry-After`.

#### Scenario: Demasiados pedidos desde una IP
- **WHEN** una misma IP registra su sexto pedido en una hora
- **THEN** el sistema responde 429 `DEMASIADAS_SOLICITUDES` con `Retry-After` y no crea el pedido

#### Scenario: Adivinar códigos de seguimiento
- **WHEN** una IP consulta 10 veces un seguimiento con código equivocado y lo intenta una vez más
- **THEN** el sistema responde 429, aunque esta vez el código sea correcto

#### Scenario: Retornos de pago repetidos
- **WHEN** una IP llama 121 veces en un minuto al retorno del pago de un pedido con su código correcto
- **THEN** la llamada 121 responde 429 `DEMASIADAS_SOLICITUDES` sin consultar el pedido

#### Scenario: Imágenes del catálogo
- **WHEN** una IP pide 601 fotos de productos en un minuto
- **THEN** la foto 601 responde 429, y en el mismo minuto esa IP todavía puede consultar el catálogo

### Requirement: Límites por teléfono
El registro de pedidos SHALL limitar a cada teléfono a:
- 5 pedidos por día en la misma tienda; si los supera, el sistema MUST responder 429 `DEMASIADAS_SOLICITUDES`;
- 2 pedidos sin atender (`PENDIENTE`) a la vez en la misma tienda; si los supera, el sistema MUST responder 409 `PEDIDOS_PENDIENTES` e indicar que espere a que la tienda atienda sus pedidos.

La tienda configura los dos topes, sin pasar los máximos de la plataforma (20 por día y 5 sin atender).

#### Scenario: Tercer pedido sin atender
- **WHEN** un teléfono tiene 2 pedidos `PENDIENTE` en la tienda y registra otro
- **THEN** el sistema responde 409 `PEDIDOS_PENDIENTES` y no crea el pedido

### Requirement: Captcha en el registro de pedidos
El registro de un pedido SHALL exigir un token de captcha de Cloudflare Turnstile, que el sistema MUST verificar en el servidor con la clave secreta de la plataforma. El sistema MUST rechazar el pedido así:
- token ausente, inválido o ya usado: 400 `CAPTCHA_INVALIDO`;
- el servicio de verificación no responde: 503 `CAPTCHA_NO_DISPONIBLE`, sin aceptar el pedido.

La clave pública del captcha SHALL entregarse en los datos públicos de la tienda.

#### Scenario: Pedido sin captcha
- **WHEN** se registra un pedido sin token de captcha
- **THEN** el sistema responde 400 `CAPTCHA_INVALIDO` y no crea el pedido

#### Scenario: Verificador caído
- **WHEN** el servicio de Turnstile no responde al verificar un token
- **THEN** el sistema responde 503 `CAPTCHA_NO_DISPONIBLE` y no crea el pedido

### Requirement: Captcha sin configurar
Si la plataforma no tiene la clave del captcha configurada, el registro de pedidos SHALL rechazarse con 503 `CAPTCHA_NO_CONFIGURADO`, salvo que el parámetro global `CAPTCHA_OBLIGATORIO` sea falso. Ese parámetro es verdadero por defecto y solo se apaga en entornos de desarrollo, donde los pedidos se aceptan sin captcha.

#### Scenario: Plataforma sin clave de captcha
- **WHEN** la plataforma no tiene la clave de Turnstile, `CAPTCHA_OBLIGATORIO` es verdadero y se registra un pedido
- **THEN** el sistema responde 503 `CAPTCHA_NO_CONFIGURADO`

### Requirement: Campo trampa
El formulario de pedido SHALL incluir un campo que una persona no ve y deja vacío. Si llega con contenido, el sistema MUST rechazar el pedido con 400 `SOLICITUD_INVALIDA`, sin indicar el motivo, y MUST contarlo como un intento para el límite de la IP.

#### Scenario: Bot que llena todo
- **WHEN** un pedido llega con el campo trampa lleno
- **THEN** el sistema responde 400 `SOLICITUD_INVALIDA` y no crea el pedido

### Requirement: Pedido sin duplicados
El registro de un pedido SHALL exigir una clave de idempotencia (`Idempotency-Key`) que genera el navegador. Repetir el registro con la misma clave dentro de 24 horas MUST devolver el mismo pedido, sin crear otro ni consumir otro correlativo. La misma clave con un contenido distinto MUST responder 409 `CLAVE_REUTILIZADA`.

#### Scenario: Doble clic al enviar
- **WHEN** el cliente envía dos veces el mismo pedido con la misma clave
- **THEN** ambas respuestas traen el mismo número `WEB-000007` y existe un solo pedido

### Requirement: Cola de pedidos de la tienda
Cada tienda SHALL tener un tope de pedidos `PENDIENTE` a la vez. La tienda lo configura entre 10 y 200; por defecto es 50. Al alcanzarlo, los registros nuevos MUST responder 503 `TIENDA_SATURADA` con `Retry-After` y un mensaje para el cliente.

La plataforma SHALL atender a la vez un número acotado de registros de pedido por tienda. Si una solicitud no puede atenderse en 2 segundos, MUST responder 503 `TIENDA_SATURADA`. Así, una tienda con mucho tráfico no frena a las demás.

#### Scenario: Tienda saturada
- **WHEN** la tienda tiene 50 pedidos `PENDIENTE` y su tope es 50
- **THEN** un pedido nuevo recibe 503 `TIENDA_SATURADA` y no se crea

### Requirement: Cantidad máxima por producto
La tienda SHALL fijar la cantidad máxima de un mismo producto en un pedido, de 1 a 999, 10 por defecto, para que un solo cliente no aparte todo el stock. Una línea que la supere MUST rechazarse con 422 `CANTIDAD_MAXIMA`, indicando el máximo. El cálculo del carrito MUST advertirlo antes.

#### Scenario: Acaparar el stock
- **WHEN** la tienda tiene la cantidad máxima en 10 y un visitante pide 40 unidades de un producto
- **THEN** el sistema responde 422 `CANTIDAD_MAXIMA` con el máximo 10 y no crea el pedido

### Requirement: Teléfonos bloqueados
Un usuario con `TIENDA_WEB:PEDIDOS` SHALL bloquear un teléfono con un motivo, desde un pedido o escribiéndolo, y SHALL desbloquearlo. Un teléfono bloqueado MUST NOT registrar pedidos en esa tienda: el sistema responde 403 `TELEFONO_BLOQUEADO`. El bloqueo no afecta a otras tiendas.

#### Scenario: Cliente que nunca recoge
- **WHEN** la tienda bloquea el teléfono +51912345678 con el motivo "Pedidos falsos" y ese teléfono registra un pedido
- **THEN** el sistema responde 403 `TELEFONO_BLOQUEADO`

### Requirement: Datos de abuso con privacidad
Cada pedido SHALL guardar un resumen irreversible (hash con sal) de la IP de origen, nunca la IP en claro. Cada rechazo por abuso (límite, captcha, campo trampa, teléfono bloqueado, saturación) MUST quedar registrado con su motivo, la tienda, la fecha y el teléfono enmascarado. La tienda SHALL ver cuántos rechazos hubo por motivo en las últimas 24 horas.

#### Scenario: Resumen de rechazos
- **WHEN** en las últimas 24 horas hubo 4 rechazos por captcha y 2 por teléfono bloqueado en la tienda
- **THEN** la tienda ve `CAPTCHA_INVALIDO` 4 y `TELEFONO_BLOQUEADO` 2, sin IPs

### Requirement: Dirección que cuentan los límites públicos
Los límites por dirección IP de la tienda web y del chat público SHALL contar la dirección del cliente, según la plataforma la determina detrás de un proxy confiable, y MUST contar las direcciones IPv6 por su prefijo /64.

#### Scenario: Visitantes distintos detrás del proxy
- **WHEN** la plataforma está detrás de un proxy confiable y un visitante agota el límite de consultas al catálogo
- **THEN** otro visitante que llega por el mismo proxy sigue viendo el catálogo

#### Scenario: Pedidos desde el mismo prefijo IPv6
- **WHEN** un visitante registra 5 pedidos en una hora desde direcciones distintas del mismo prefijo /64 e intenta un sexto
- **THEN** el sistema responde 429 `DEMASIADAS_SOLICITUDES` y no crea el pedido

### Requirement: Intentos de seguimiento contados antes de comparar
Cada consulta de seguimiento, de cancelación o de retorno del pago SHALL descontar un intento del límite de códigos equivocados antes de comparar el código, y devolverlo si el código es correcto. Las consultas en paralelo MUST NOT superar el límite.

#### Scenario: Ráfaga de códigos al azar
- **WHEN** una IP sin intentos fallidos envía a la vez 50 consultas de seguimiento con códigos equivocados y el límite es 10 por hora
- **THEN** a lo sumo 10 consultas comparan el código y las demás responden 429

#### Scenario: Código correcto
- **WHEN** una IP consulta 30 veces en una hora el seguimiento de su pedido con el código correcto
- **THEN** todas las consultas responden el pedido y la IP conserva sus 10 intentos de código equivocado
