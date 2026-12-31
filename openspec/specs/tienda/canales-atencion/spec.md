# tienda/canales-atencion Specification

## Purpose

Permite que el negocio conecte sus canales de atención, empezando por su propio número de WhatsApp Business, para recibir y responder los mensajes de sus clientes desde el sistema, con su horario y sus mensajes automáticos.

## Requirements

### Requirement: Módulo y permisos de la mesa de ayuda
El sistema SHALL ofrecer el módulo contratable `MESA_AYUDA`, que depende de `VENTAS` y se incluye en los planes PRUEBA y PRO. Sus permisos son:
- `MESA_AYUDA:CONFIGURAR`: canales, horario, respuestas rápidas, etiquetas, categorías y SLA;
- `MESA_AYUDA:ATENDER`: bandeja, respuestas y tickets;
- `MESA_AYUDA:SUPERVISAR`: todas las conversaciones y tickets, reasignación de conversaciones y métricas.

Con el módulo inactivo, sus rutas MUST responder 403 y sus canales MUST dejar de recibir.

#### Scenario: Sin el módulo
- **WHEN** una empresa sin el módulo `MESA_AYUDA` consulta su bandeja de conversaciones
- **THEN** el sistema responde 403

#### Scenario: Módulo desactivado con un canal conectado
- **WHEN** la empresa desactiva `MESA_AYUDA` y llega un mensaje a su webhook de WhatsApp
- **THEN** el mensaje no se registra y el webhook responde 404

### Requirement: Conexión del WhatsApp del negocio
Un usuario con `MESA_AYUDA:CONFIGURAR` SHALL conectar el número de WhatsApp Business de su empresa con:
- el identificador del número;
- el identificador de la cuenta de WhatsApp Business;
- el token de acceso;
- el secreto de la aplicación.

La empresa MUST tener a lo sumo un canal de WhatsApp activo. El canal queda inactivo hasta verificarlo. La respuesta trae la dirección del webhook y el token de verificación que el negocio registra en Meta.

#### Scenario: Conectar el número
- **WHEN** se conecta un número de WhatsApp con sus credenciales
- **THEN** el canal queda conectado e inactivo, con su dirección de webhook y su token de verificación

#### Scenario: Segundo número activo
- **WHEN** la empresa intenta activar un segundo canal de WhatsApp
- **THEN** el sistema responde 409 `CANAL_ACTIVO_EXISTENTE`

### Requirement: Credenciales del canal protegidas
Las credenciales del canal SHALL guardarse cifradas y MUST NOT devolverse en ninguna respuesta, registro ni error. Las consultas muestran solo los últimos 4 caracteres de cada una. Reemplazar una credencial MUST exigir su valor completo.

#### Scenario: Consulta del canal
- **WHEN** se consulta un canal cuyo token de acceso termina en "x9Qz"
- **THEN** la respuesta muestra solo "••••x9Qz"

### Requirement: Verificación y activación del canal
Antes de activar el canal, el sistema SHALL verificar sus credenciales consultando el número en Meta. Si fallan, MUST responder 422 `CREDENCIALES_INVALIDAS` con el mensaje de Meta. Desactivar el canal MUST impedir los envíos y dejar de registrar los mensajes nuevos. El historial se conserva.

#### Scenario: Token vencido
- **WHEN** se intenta activar un canal cuyo token Meta rechaza
- **THEN** el sistema responde 422 `CREDENCIALES_INVALIDAS` y el canal sigue inactivo

### Requirement: Webhook de WhatsApp
El webhook público del canal SHALL:
- responder al desafío de suscripción de Meta solo con el token de verificación correcto (si no, 403);
- verificar la firma de cada notificación con el secreto de la aplicación (si no coincide, 401 sin registrar nada).

#### Scenario: Suscripción con token equivocado
- **WHEN** Meta solicita la suscripción del webhook con un token de verificación distinto
- **THEN** el sistema responde 403

#### Scenario: Notificación con firma inválida
- **WHEN** llega una notificación de mensaje con una firma que no corresponde al secreto
- **THEN** el sistema responde 401 y no registra el mensaje

### Requirement: Recepción de mensajes de WhatsApp
Un mensaje entrante SHALL quedar en la conversación de su contacto. Pueden ser de texto, imagen, audio, documento, ubicación o contacto. Un mensaje repetido, con el mismo identificador de WhatsApp, MUST NOT registrarse dos veces. Un tipo no soportado se registra con su tipo y un texto que lo indica.

#### Scenario: Mensaje repetido
- **WHEN** Meta entrega dos veces el mismo mensaje "¿Tienen gaseosas?"
- **THEN** la conversación tiene ese mensaje una sola vez

### Requirement: Estados de entrega de WhatsApp
Los estados que informa WhatsApp para un mensaje saliente SHALL actualizarlo en este orden: `ENVIADO`, `ENTREGADO`, `LEIDO`. Un estado anterior que llega tarde MUST NOT retroceder el mensaje. Un `FALLIDO` registra el error.

#### Scenario: Estado fuera de orden
- **WHEN** llega `ENTREGADO` después de `LEIDO` para el mismo mensaje
- **THEN** el mensaje sigue `LEIDO`

### Requirement: Ventana de atención de WhatsApp
El sistema SHALL permitir responder con texto libre o adjuntos solo dentro de las 24 horas siguientes al último mensaje del cliente en ese canal. Fuera de esa ventana, solo MUST enviarse una plantilla aprobada. Un texto libre fuera de la ventana responde 422 `VENTANA_CERRADA`. La conversación indica hasta cuándo está abierta su ventana.

#### Scenario: Respuesta al día siguiente
- **WHEN** se intenta responder con texto libre 30 horas después del último mensaje del cliente
- **THEN** el sistema responde 422 `VENTANA_CERRADA`

### Requirement: Plantillas de WhatsApp
Un usuario con `MESA_AYUDA:CONFIGURAR` SHALL registrar las plantillas que el negocio tiene aprobadas en Meta, cada una con su nombre, su idioma y la cantidad de parámetros. Enviar una plantilla MUST exigir esa cantidad de parámetros (si no, 400).

#### Scenario: Retomar contacto con plantilla
- **WHEN** se envía la plantilla "seguimiento_pedido" con sus 2 parámetros fuera de la ventana de 24 horas
- **THEN** el mensaje sale con la plantilla y queda en la conversación

### Requirement: Horario de atención
Un usuario con `MESA_AYUDA:CONFIGURAR` SHALL configurar el horario de atención por día de la semana, en hora de Lima, con uno o dos tramos por día.

#### Scenario: Horario partido
- **WHEN** se configura el lunes de 09:00 a 13:00 y de 15:00 a 19:00
- **THEN** a las 14:00 del lunes el negocio está fuera de horario

### Requirement: Mensajes automáticos
La empresa SHALL configurar dos mensajes automáticos opcionales:
- **De bienvenida:** se envía cuando un contacto escribe por primera vez.
- **Fuera de horario:** se envía cuando llega un mensaje fuera del horario de atención, como máximo una vez cada 12 horas por conversación.

Los mensajes automáticos MUST quedar en la conversación marcados como automáticos y MUST NOT contar como primera respuesta.

#### Scenario: Mensaje fuera de horario
- **WHEN** un cliente escribe a las 22:00 y vuelve a escribir a las 22:10
- **THEN** recibe un solo mensaje fuera de horario, y la conversación sigue sin primera respuesta

### Requirement: Parámetros de plantilla limpios en la mesa de ayuda
Antes de enviar una plantilla de WhatsApp desde la mesa de ayuda, cada parámetro SHALL limpiarse: los saltos de línea, las tabulaciones y los caracteres de control pasan a espacio, y los espacios seguidos se juntan en uno.

#### Scenario: Parámetro con tabulación
- **WHEN** un usuario envía una plantilla con el parámetro "Pedido\t123"
- **THEN** la plantilla sale con el parámetro "Pedido 123"
