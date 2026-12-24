# Design

## Context

Ver proposal.md (Why). Esto es lo que ya existe y condiciona el diseño:

- **WhatsApp de la plataforma.** El módulo `notificaciones` envía plantillas por WhatsApp Cloud (`ClienteWhatsAppCloud`) con un solo número de la plataforma. Las credenciales vienen de variables de entorno y el módulo no recibe mensajes. La mesa de ayuda necesita lo contrario: un número por empresa que recibe y responde.
- **Patrón de `pagos-en-linea`.** Ya resuelve un problema parecido:
  - credenciales por empresa cifradas con AES-GCM;
  - un webhook público con un token por cuenta, resuelto a la empresa por un directorio en la base de control (`DirectorioPagos` en `FiltroContextoEmpresa`);
  - procesamiento después del commit;
  - dobles de prueba con `@Primary` en `CanalesDePrueba`.
- **Tienda pública.** Las rutas de la tienda pública (`/api/v1/publico/tiendas/{slug}`) ya resuelven la empresa, y tiendaweb tiene su propia protección en el paquete interno `proteccion`:
  - captcha (`VerificadorCaptcha`);
  - límites por IP (`LimitadorPublico`);
  - teléfonos bloqueados;
  - hash de IP.
- **Archivos y avisos.**
  - Archivos: `AlmacenArchivos` (compartido) guarda en disco por empresa, y las fotos detectan su tipo por el contenido.
  - Avisos: la bandeja reúne `FuenteVencimientos` de cada módulo por fecha (`LocalDate`). Cada módulo declara su propia fuente.
- **Migraciones.** La última de empresa es `V1_47` y la última de control es `V1_17`. Las de este cambio son `V1_48` y `V1_18`; si `pagos-en-linea` agrega otra antes del archivo, se corren.

## Goals / Non-Goals

**Goals:**
- Un módulo `tienda/mesaayuda` que no conozca las tablas de ventas ni de tiendaweb. Todo cruce pasa por API o contratos de `compartido`, y `ArquitecturaModulosTest` lo verifica.
- Un canal de mensajería detrás de una interfaz. Agregar correo, Messenger o Instagram después no cambia la bandeja ni los tickets.
- Webhook idempotente y rápido: Meta reintenta si no recibe 200 a tiempo.
- Todo verificable con dobles, sin llamar a Meta en las pruebas.

**Non-Goals:**
- Tiempo real: no hay WebSocket ni SSE. La bandeja y el chat consultan con cursores.
- SLA en horas hábiles: los plazos son horas corridas.
- Retención automática de mensajes y adjuntos: queda como pregunta abierta.
- Reunir los directorios de webhooks de pagos y de la mesa de ayuda.

## Decisions

### 1. Módulo `tienda/mesaayuda` y fronteras
- **Ventas.** La mesa de ayuda depende de `ventas`, la dependencia obligatoria del módulo, a través de `VentasApi`. Se agregan tres operaciones:
  - `clientesPorTelefono(telefono)`;
  - `resumenCliente(clienteId)`: últimas 5 ventas y saldo por cobrar;
  - `crearCliente(nombre, telefono)`.
- **Pedidos web.** `TIENDA_WEB` es opcional, así que los pedidos se consultan con el contrato `PedidosWebConsulta` en `compartido`, con `porTelefono` y `porNumero`. Lo implementa tiendaweb y la mesa de ayuda lo usa con `ObjectProvider`. Sin tiendaweb, la ficha no muestra pedidos y la detección de `WEB-000000` no vincula.
- **Chat web.** Las rutas públicas viven en **tiendaweb**, que ya tiene la resolución de la tienda, el captcha, los límites y los teléfonos bloqueados. Delega en el contrato `ChatAtencion` de `compartido` (iniciar, enviar, consultar, disponible), que implementa la mesa de ayuda. Sin la mesa de ayuda, o con el chat deshabilitado, las rutas responden 404 `CHAT_NO_DISPONIBLE`. Es el mismo patrón que `CobrosEnLinea`.
  - *Alternativa descartada:* que la mesa de ayuda exponga las rutas públicas. Obligaría a sacar la protección de tiendaweb a `compartido` o a duplicarla.

### 2. Interfaz de canal
`CanalMensajeria`, en el paquete `canales`, con estas operaciones:
- `tipo()`;
- `verificar(cred)`, que devuelve un error opcional;
- `enviarTexto`, `enviarAdjunto` y `enviarPlantilla`, que devuelven el id externo;
- `descargarAdjunto(cred, mediaId)`;
- `verificarFirma(cred, cabeceras, cuerpo)`;
- `interpretar(cuerpo)`, que devuelve los mensajes entrantes y los estados.

`WhatsAppCloud` la implementa contra la Graph API, cuya base es configurable (`app.mesa-ayuda.whatsapp.url-base`):
- `GET /{phone-number-id}` para verificar;
- `POST /{phone-number-id}/messages` para enviar;
- `POST /{phone-number-id}/media` para subir un adjunto;
- `GET /{media-id}` y luego la URL que devuelve, con el token, para descargar.

La firma es `X-Hub-Signature-256: sha256=<hex HMAC-SHA256(appSecret, cuerpo crudo)>` y se compara en tiempo constante. El desafío de suscripción es `GET ?hub.mode=subscribe&hub.verify_token=…&hub.challenge=…`.

Las llamadas HTTP están detrás de `ClienteMeta`. En las pruebas, `MetaDePrueba` (`@Primary`) lo reemplaza: guarda lo enviado y puede simular fallos y respuestas de verificación. El canal `CHAT_WEB` no tiene proveedor externo: sus mensajes salientes quedan `ENTREGADO` al guardarse y `LEIDO` cuando el visitante los consulta.

### 3. Webhook y directorio
- La tabla de control `canal_atencion_directorio (token PK, empresa_id, canal_id)` y el servicio `DirectorioCanales` (JDBC con caché) siguen el patrón de `DirectorioPagos`.
- `FiltroContextoEmpresa` resuelve `/api/v1/publico/mesa-ayuda/whatsapp/{token}`: exige que la empresa exista, que su esquema esté sano y que el módulo esté activo. Si no, 404.
- El token tiene 32 bytes aleatorios en base64url. El token de verificación de Meta es otro valor aleatorio del canal, y también se guarda cifrado.
- El webhook valida la firma y guarda, en una sola transacción, los mensajes y los estados interpretados. Los mensajes llevan un índice único `(canal_id, id_externo)`; un duplicado se ignora con `ON CONFLICT DO NOTHING`. Luego responde 200.
- Las descargas de adjuntos, los mensajes automáticos y los vínculos con pedidos ocurren después del commit (`@TransactionalEventListener(AFTER_COMMIT)` con `REQUIRES_NEW`), en un ejecutor de hilos virtuales. Con `app.mesa-ayuda.procesamiento-sincrono=true` (pruebas) son síncronos.
- *Alternativa descartada:* procesar todo antes de responder. Descargar un audio puede tardar más que el tiempo de espera de Meta.

### 4. Credenciales
- `CifradorAesGcm` va a `compartido` como utilidad sin estado: recibe la clave, usa IV de 12 bytes y produce Base64.
- La mesa de ayuda lo usa con `MESA_AYUDA_CLAVE_CIFRADO`. Una clave propia permite rotarla sin tocar pagos.
- `pagos` conserva su `Credenciales` por ahora, para no tocar un cambio en curso; migrarlo es una tarea menor posterior.
- Sin la clave, las rutas de canales responden 503 `MESA_AYUDA_NO_CONFIGURADA`.

### 5. Modelo de datos (empresa)
- `canal_atencion`: tipo `WHATSAPP` o `CHAT_WEB`, credenciales cifradas, máscara, token, activo, verificado.
- `contacto_atencion`: nombre, teléfono E.164 (único si no es nulo), cliente_id, anonimizado.
- `conversacion`:
  - claves: contacto, canal, estado, asignado_a;
  - tiempos: ventana_hasta, primer_mensaje_en, primera_respuesta_en, resuelta_en, actualizado_en;
  - fuera_de_horario, cierre_automatico, pedido_ref;
  - token del chat como hash (`token_chat_hash`) y `ultima_actividad`.

  El índice único parcial `(contacto_id, canal_id) WHERE estado <> 'RESUELTA'` garantiza una sola conversación viva por contacto y canal.
- `mensaje_atencion`:
  - `secuencia BIGSERIAL` como cursor del chat y de la bandeja;
  - dirección (`ENTRANTE`, `SALIENTE`, `NOTA`) y tipo;
  - texto, id_externo, estado, error, usuario_id, automático.
- `adjunto_atencion`: ruta, tipo, tamaño, sha256 y estado (`PENDIENTE`, `DESCARGADO`, `FALLIDO`).
- Configuración y apoyo: `etiqueta_atencion` y `conversacion_etiqueta`, `respuesta_rapida`, `plantilla_whatsapp`, `horario_atencion` (día, tramo 1 o 2, desde, hasta) y `config_atencion` (fila única: mensajes automáticos, días de cierre, chat habilitado, saludo, SLA por prioridad).
- Historial: `conversacion_evento`.
- Tickets: `ticket_atencion` y `ticket_evento`.
- Numeración: `secuencia_ticket` (fila con bloqueo, sin huecos, como el número de pedido web).
- Lista: `CATEGORIA_TICKET`, con su semilla, en la lista de valores de empresa.

### 6. Envío de mensajes salientes
- El mensaje se guarda `PENDIENTE` en la transacción de la petición y se envía después del commit. El resultado actualiza el estado y el id externo, que es el que luego empareja los estados del webhook.
- Para que no se desordenen, los envíos de una misma conversación se serializan con un candado por conversación (un mapa de `ReentrantLock` con desalojo).
- El reintento de un `FALLIDO` vuelve a encolar el mismo mensaje.
- La ventana de 24 horas se valida al pedir el envío con `ventana_hasta`, que se actualiza con cada mensaje entrante.
- Los estados de WhatsApp solo avanzan, según el orden `ENVIADO < ENTREGADO < LEIDO`. `FALLIDO` gana sobre `ENVIADO`.

### 7. Asignación concurrente
- **Tomar una conversación:** `UPDATE conversacion SET asignado_a = ? WHERE id = ? AND asignado_a IS NULL`. Si no cambia ninguna fila, 409 `CONVERSACION_ASIGNADA`.
- **Responder sin asignar:** hace lo mismo de forma implícita.
- **Reasignar:** usa bloqueo de fila.

### 8. Contacto, cliente y pedido
- **Teléfono.** Se normaliza a E.164. El `wa_id` de WhatsApp viene sin `+`, y un número peruano de 9 dígitos que empieza con 9 recibe `+51`.
- **Vínculo con un cliente.** Es automático solo si `clientesPorTelefono` devuelve exactamente uno. Si no, queda para el usuario.
- **Pedido mencionado.** La expresión `\bWEB-\d{6}\b` sobre el texto entrante busca el pedido con `porNumero`, y la conversación guarda `pedido_ref`. Solo se vincula el primer número válido de cada mensaje.

### 9. Horario y mensajes automáticos
- El horario se evalúa en `America/Lima` (`Fechas.ZONA`).
- **Bienvenida:** cuando el contacto se crea.
- **Fuera de horario:** si el mensaje entra fuera de horario y la conversación no recibió uno en las últimas 12 horas (marca en la conversación).
- Ambos son mensajes `SALIENTE` con `automatico = true`. No ocupan `primera_respuesta_en` y no asignan la conversación.

### 10. SLA de tickets
Cada ticket guarda:
- `vence_primera_respuesta = creado_en + horas`;
- `vence_resolucion = creado_en + horas + pausa_acumulada`;
- `pausado_desde`;
- `primera_respuesta_en`;
- `cumple_primera_respuesta` y `cumple_resolucion`, nulos mientras no se sabe.

Cómo cambian:
- **Espera.** Entrar a `EN_ESPERA` fija `pausado_desde`. Salir suma la espera a `pausa_acumulada` y recalcula `vence_resolucion`.
- **Prioridad.** Cambiarla recalcula ambos vencimientos desde `creado_en`.
- **Primera respuesta.** La fija el primer mensaje saliente no automático en una conversación vinculada después de la creación, o el primer paso a `EN_PROCESO`.

Un proceso programado, cada minuto y por empresa activa:
- marca como incumplido el plazo vencido que todavía no se cumplió;
- cierra los tickets `RESUELTO` de más de 7 días;
- resuelve las conversaciones `PENDIENTE` vencidas;
- reintenta los adjuntos `FALLIDO`, hasta 3 veces.

Se desactiva con `app.mesa-ayuda.programado=false` (pruebas) y las pruebas lo invocan con una hora simulada.

La fuente de avisos `TICKET_ATENCION` (`FuenteVencimientos`) lista los tickets abiertos con la fecha de Lima de `vence_resolucion`.

### 11. Consultas periódicas
- **Bandeja:** `GET /conversaciones?cambiosDesde=<instante>` devuelve las que cambiaron después de ese instante (índice por `actualizado_en`) y un `hasta` para la siguiente consulta.
- **Visitante del chat:** consulta con `despuesDe=<secuencia>`.
- Las dos respuestas están limitadas a 100 elementos.

### 12. Métricas
- Se calculan con SQL sobre las columnas guardadas: `primer_mensaje_en`, `primera_respuesta_en`, `resuelta_en`, `fuera_de_horario` y los mensajes.
- La mediana usa `percentile_cont(0.5)`.
- El período va por fechas de Lima sobre `primer_mensaje_en` (conversaciones) y `creado_en` (tickets).
- No hay tablas de agregados: el volumen esperado de una tienda pequeña no lo necesita.

### 13. Anonimización
En una transacción:
- se borran el texto de los mensajes y los archivos de los adjuntos (los archivos, después del commit);
- el contacto queda `nombre = 'Contacto anonimizado'`, `telefono = null` y `cliente_id = null`;
- las conversaciones quedan con `pedido_ref = null`.

Las marcas de tiempo y los estados quedan, así que las métricas no cambian. Si el mismo teléfono vuelve a escribir, se crea un contacto nuevo.

### 14. Rutas
Siguen la convención de rutas de `backend/README.md`.

**Configuración** (`/api/v1/mesa-ayuda`, CONFIGURAR):
- `canales`, `canales/{canalId}/credenciales`, `/estado` y `/verificacion`;
- `plantillas`, `horario`, `configuracion`, `etiquetas` y `respuestas-rapidas`.

**Atención:**
- `GET /conversaciones` y `GET /conversaciones/{id}`;
- `POST /{id}/asignacion` (tomar o asignar);
- `PATCH /{id}/estado`;
- `POST /{id}/mensajes` (texto, adjunto multipart o plantilla) y `POST /{id}/mensajes/{mensajeId}/reintento`;
- `POST /{id}/notas`;
- `PUT` y `DELETE /{id}/etiquetas/{etiquetaId}`;
- `GET /contactos/{id}`, `PUT /contactos/{id}/cliente` y `POST /contactos/{id}/anonimizacion`;
- `GET /adjuntos/{id}`.

**Tickets** (`/api/v1/tickets`): `POST`, `GET`, `GET /{id}`, `PATCH /{id}/estado`, `PATCH /{id}` (prioridad, responsable, categoría) y `POST /{id}/comentarios`.

**Métricas:** `GET /api/v1/mesa-ayuda/metricas?desde&hasta&canal&usuarioId`.

**Rutas públicas:**
- `GET`/`POST /api/v1/publico/mesa-ayuda/whatsapp/{token}`;
- en tiendaweb: `POST /api/v1/publico/tiendas/{slug}/chat` y `GET`/`POST /api/v1/publico/tiendas/{slug}/chat/mensajes`, con la cabecera `X-Chat-Token`.

## Risks / Trade-offs

- **[Un número en la API Cloud deja de funcionar en la app WhatsApp Business del celular]** → El README lo explica y recomienda un número dedicado a la atención. La coexistencia requiere el registro embebido, que está fuera de alcance.
- **[Los tokens temporales de Meta vencen en 24 horas]** → El README pide un token permanente de usuario del sistema. Un envío rechazado por token deja el mensaje `FALLIDO` con el error, y la verificación lo detecta.
- **[Consultas periódicas frecuentes de muchas bandejas abiertas]** → Cursores indexados y respuestas acotadas. El límite por IP del chat también lo protege.
- **[Mensajes desordenados por envíos en paralelo]** → Envío serializado por conversación (decisión 6).
- **[Adjuntos que llenan el disco]** → Límites por tipo y tamaño. La retención queda como pregunta abierta.
- **[Datos personales (Ley 29733)]** → Anonimización irreversible. Los teléfonos se muestran completos solo a los usuarios de la mesa de ayuda; el chat público nunca devuelve datos de otros contactos.
- **[Mantener dos directorios de webhooks]** → Mismo patrón y poco código. Unificarlos queda para cuando haya un tercer caso.

## Migration Plan

1. Control `V1_18__mesa_ayuda.sql`: el módulo `MESA_AYUDA` (depende de `VENTAS`) con sus permisos en los planes 1 y 3, y `canal_atencion_directorio`.
2. Empresa `V1_48__mesa_ayuda.sql`: las tablas, los índices y la semilla de `CATEGORIA_TICKET` y `config_atencion` para las empresas existentes (patrón `WHERE EXISTS`).
3. `EsquemaAnterior.SIN_MESA_AYUDA`, para las pruebas de migración, con la versión `1.48` en el historial de Flyway.
4. Volver atrás: desactivar el módulo deja de recibir y de mostrar sin perder datos. Las migraciones no se revierten.

## Open Questions

- ¿Cuánto tiempo se guardan los mensajes y los adjuntos antes de borrarlos solos? Se puede agregar como parámetro y proceso sin cambiar estos specs.
- ¿Conviene un aviso a los usuarios cuando llega una conversación nueva (por ejemplo, en el resumen diario)? Hoy la bandeja se consulta periódicamente.
