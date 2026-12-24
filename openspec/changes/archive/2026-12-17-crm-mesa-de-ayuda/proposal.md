# Proposal

## Why

Los clientes de una tienda pequeña escriben por WhatsApp para preguntar precios, coordinar pedidos y reclamar. Hoy esas conversaciones viven en el celular de quien atiende. Nadie más las ve, se pierden cuando esa persona falta y no se cruzan con las ventas, los pedidos ni la deuda del cliente. El sistema ya tiene tienda web, pedidos y clientes, pero le falta la parte CRM: atender a los clientes desde un solo lugar, entre varias personas, con seguimiento y medición.

## What Changes

- **Nuevo módulo contratable `MESA_AYUDA`.**
  - Depende de `VENTAS`, porque usa sus clientes, y entra en los planes PRUEBA y PRO.
  - Sus permisos son `MESA_AYUDA:CONFIGURAR` (canales, horario, respuestas rápidas, categorías y SLA), `MESA_AYUDA:ATENDER` (bandeja, respuestas, tickets) y `MESA_AYUDA:SUPERVISAR` (todas las conversaciones, reasignación y métricas).
- **Canal WhatsApp del negocio.**
  - La empresa conecta su propio número de WhatsApp Business (API Cloud de Meta) con credenciales cifradas que nunca se devuelven. La conexión se verifica antes de activarla.
  - Meta envía los mensajes y los estados de entrega a un webhook con un token por canal. La firma se verifica y los mensajes repetidos no se duplican.
  - Fuera de la ventana de 24 horas que impone WhatsApp, solo se responde con plantillas aprobadas, que el negocio registra.
  - Este número es distinto del número de la plataforma que envía los resúmenes de avisos.
- **Chat web en la tienda.** El visitante de la tienda pública abre un chat sin cuenta, con captcha y límites antiabuso, y sigue la conversación con un token propio. Cuando la tienda responde, el visitante lo ve al consultar.
- **Bandeja omnicanal.**
  - Cada conversación es el caso, con estados `ABIERTA`, `PENDIENTE` y `RESUELTA`.
  - Las conversaciones se asignan a un usuario y llevan etiquetas, notas internas, búsqueda y filtros.
  - Los mensajes salientes tienen estados de entrega y se pueden reintentar.
  - Los adjuntos entrantes (imagen, audio, documento) se guardan, y se pueden enviar imágenes y PDF.
- **Ficha del contacto, unida al resto del sistema.**
  - El contacto se vincula a un cliente por su teléfono, o a mano.
  - La ficha muestra sus pedidos web, sus ventas y su saldo por cobrar.
  - Un número de pedido (`WEB-000123`) escrito en un mensaje vincula la conversación con ese pedido.
  - Se puede anonimizar un contacto a pedido del titular de los datos.
- **Respuestas rápidas** con variables (nombre del cliente, de la tienda, número de pedido).
- **Horario de atención** con mensaje de bienvenida en el primer contacto y mensaje automático fuera de horario.
- **Tickets con SLA, aparte de la conversación.**
  - Se crean desde una conversación, o a mano, para casos que necesitan seguimiento: reclamos, cambios, garantías.
  - Llevan categoría configurable, prioridad, responsable, estados y plazos de primera respuesta y de resolución por prioridad. El plazo se pausa mientras se espera al cliente.
  - Los tickets por vencer y vencidos aparecen en la bandeja de avisos.
- **Métricas de atención por período, canal y usuario:**
  - conversaciones y mensajes;
  - tiempo de primera respuesta y de resolución;
  - tickets por categoría y cumplimiento de SLA.

## Capabilities

### New Capabilities
- `tienda/canales-atencion`: módulo `MESA_AYUDA`; conexión del WhatsApp del negocio con credenciales cifradas, verificación y webhook firmado; ventana de 24 horas y plantillas; horario de atención y mensajes automáticos.
- `tienda/chat-web`: chat público de la tienda sin cuenta: inicio con captcha, token de conversación, envío y consulta de mensajes, y límites antiabuso.
- `tienda/conversaciones`: bandeja omnicanal (contactos, conversaciones y mensajes con estados y adjuntos), asignación, etiquetas, notas, respuestas rápidas, ficha del contacto vinculada a clientes, pedidos y ventas, y anonimización.
- `tienda/tickets-atencion`: tickets con categoría, prioridad, responsable, estados, SLA con pausa, historial y avisos de vencimiento.
- `tienda/metricas-atencion`: indicadores de atención por período, canal y usuario.

### Modified Capabilities
(ninguna)

Las fuentes nuevas de la bandeja de avisos se declaran en la capacidad que las genera, como ya se hizo con `PEDIDO_WEB` y `COBRO_EN_LINEA`.

## Impact

- **Código nuevo:** módulo Maven `tienda/mesaayuda` (`pe.gestion.mesaayuda`), que contiene:
  - la interfaz `CanalMensajeria` con la implementación de WhatsApp Cloud;
  - el chat web;
  - la bandeja, los contactos, las respuestas rápidas, los tickets, las métricas y los procesos programados (SLA y cierre automático).
- **Plataforma:**
  - directorio de canales para resolver la empresa desde el webhook público;
  - en `FiltroContextoEmpresa`, las rutas del webhook y del chat bajo la tienda pública.
- **Compartido:** contratos para no acoplar los módulos:
  - `ChatAtencion`: lo implementa la mesa de ayuda y lo usa la tienda pública para el chat web, con su captcha y sus límites;
  - `PedidosWebConsulta`: lo implementa tiendaweb y da los pedidos por teléfono y por número.
- **Ventas:** `VentasApi` agrega los clientes por teléfono, el resumen del cliente (últimas ventas y saldo) y el alta de un cliente.
- **Tiendaweb:** las rutas públicas del chat (`/api/v1/publico/tiendas/{slug}/chat…`) y la indicación de chat disponible en la tienda pública.
- **Base de datos:**
  - control: módulo `MESA_AYUDA` con sus permisos y planes, y tabla `canal_atencion_directorio`;
  - empresa: tablas de canal, contacto, conversación, mensaje, adjunto, etiqueta, respuesta rápida, plantilla, horario, ticket con eventos, y la lista `CATEGORIA_TICKET`.
- **Archivos:** los adjuntos van a `ARCHIVOS_DIR`, separados por empresa.
- **Configuración:** reutiliza el cifrado AES-GCM con `MESA_AYUDA_CLAVE_CIFRADO` y la base pública `MESA_AYUDA_URL_PUBLICA` para la dirección del webhook. No agrega dependencias.
- **Fuera de alcance:**
  - correo, Messenger e Instagram (la interfaz de canales los deja preparados);
  - el registro embebido de Meta;
  - el libro de reclamaciones de INDECOPI;
  - bots y respuestas con IA;
  - asignación automática;
  - tiempo real por WebSocket o SSE (la bandeja y el chat consultan periódicamente);
  - campañas masivas por WhatsApp;
  - el frontend.
