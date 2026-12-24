## MODIFIED Requirements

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

## ADDED Requirements

### Requirement: Intentos de seguimiento contados antes de comparar
Cada consulta de seguimiento, de cancelación o de retorno del pago SHALL descontar un intento del límite de códigos equivocados antes de comparar el código, y devolverlo si el código es correcto. Las consultas en paralelo MUST NOT superar el límite.

#### Scenario: Ráfaga de códigos al azar
- **WHEN** una IP sin intentos fallidos envía a la vez 50 consultas de seguimiento con códigos equivocados y el límite es 10 por hora
- **THEN** a lo sumo 10 consultas comparan el código y las demás responden 429

#### Scenario: Código correcto
- **WHEN** una IP consulta 30 veces en una hora el seguimiento de su pedido con el código correcto
- **THEN** todas las consultas responden el pedido y la IP conserva sus 10 intentos de código equivocado
