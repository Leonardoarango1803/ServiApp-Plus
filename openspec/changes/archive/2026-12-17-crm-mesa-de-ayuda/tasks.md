# Tasks

## 1. Base del módulo

- [x] 1.1 Crear el módulo Maven `tienda/mesaayuda` (`pe.gestion.mesaayuda`) y registrarlo en el `pom.xml` raíz y en `app`. Agregar sus paquetes de entidades a `ConfiguracionPersistencia`. Verificar con `ArquitecturaModulosTest`.
- [x] 1.2 Escribir la migración de control `V1_18`: el módulo `MESA_AYUDA` (depende de `VENTAS`) con los permisos CONFIGURAR, ATENDER y SUPERVISAR en los planes PRUEBA y PRO, y `canal_atencion_directorio`. Verificar que una empresa nueva recibe el módulo y que una empresa sin él recibe 403 en `/api/v1/mesa-ayuda/**`.
- [x] 1.3 Escribir la migración de empresa `V1_48` con las tablas, los índices (único parcial de conversación viva, `(canal_id, id_externo)`, `actualizado_en`) y la semilla de `CATEGORIA_TICKET` y `config_atencion` para las empresas existentes. Agregar `EsquemaAnterior.SIN_MESA_AYUDA` y verificar que pasan las pruebas de migración (`CajaConfiguracionTest`, `ComprasMigracionTest`, `CuentasDineroTest`, `PlanillaMigracionTest`, `CuentasPorCobrarTest`).
- [x] 1.4 Mover el cifrado AES-GCM a `compartido` (`CifradorAesGcm`) con prueba unitaria de ida y vuelta y de clave errónea. Configurar `MESA_AYUDA_CLAVE_CIFRADO` y `MESA_AYUDA_URL_PUBLICA` en `application.yml` y una clave aleatoria en `PruebaIntegracion`.

## 2. Canal WhatsApp

- [x] 2.1 Definir `CanalMensajeria` e implementar `WhatsAppCloud` sobre `ClienteMeta`: verificación, envío de texto, adjunto y plantilla, descarga de adjuntos, firma `X-Hub-Signature-256` e interpretación de mensajes y estados. Crear `MetaDePrueba` (`@Primary`) en `CanalesDePrueba`. Verificar el formato de las peticiones y la interpretación de un cuerpo de ejemplo de Meta con una prueba.
- [x] 2.2 Implementar la gestión de canales: conectar, consultar con credenciales enmascaradas, reemplazar credenciales, verificar, activar (422 `CREDENCIALES_INVALIDAS`, 409 `CANAL_ACTIVO_EXISTENTE`) y desactivar, y 503 `MESA_AYUDA_NO_CONFIGURADA` sin clave. Registrar el token en el directorio de control. Verificar con una prueba que ninguna respuesta contiene una credencial completa.
- [x] 2.3 Resolver `/api/v1/publico/mesa-ayuda/whatsapp/{token}` en `FiltroContextoEmpresa` e implementar el desafío de suscripción (403 con token erróneo) y la recepción firmada (401 sin registrar). Debe ser idempotente por id externo y procesar después del commit. Verificar con pruebas el desafío, la firma inválida, el mensaje repetido y el módulo desactivado (404).
- [x] 2.4 Aplicar los estados de entrega solo hacia adelante, guardar `FALLIDO` con su error y validar la ventana de 24 horas (422 `VENTANA_CERRADA`). Implementar las plantillas registradas con su cantidad de parámetros (400). Verificar con pruebas el estado fuera de orden, la ventana cerrada y el envío de plantilla.

## 3. Bandeja de conversaciones

- [x] 3.1 Implementar contactos con teléfono E.164 y el vínculo con cliente a través de `VentasApi` (`clientesPorTelefono`, `resumenCliente`, `crearCliente`): automático solo con un único cliente, y manual. Verificar con pruebas el vínculo por teléfono, el teléfono repetido y el mismo contacto por dos canales.
- [x] 3.2 Implementar conversaciones con sus estados, una viva por contacto y canal, la reapertura con un mensaje nuevo después de `RESUELTA`, y el historial. Verificar con pruebas el ciclo `ABIERTA` → `PENDIENTE` → `RESUELTA` y el cliente que vuelve a escribir.
- [x] 3.3 Implementar la bandeja con visibilidad por permiso (ATENDER: sin asignar y propias; SUPERVISAR: todas), filtros, texto y `cambiosDesde`. Implementar la asignación concurrente (409 `CONVERSACION_ASIGNADA`) y la reasignación. Verificar con pruebas la visibilidad por rol y la toma simultánea.
- [x] 3.4 Implementar las respuestas salientes en cola después del commit, serializadas por conversación, con estados y reintento. Verificar con pruebas que un envío rechazado queda `FALLIDO`, que el reintento lo envía y que el orden se mantiene.
- [x] 3.5 Implementar adjuntos: descarga de los entrantes con reintento, tipo detectado por contenido y límites; envío de JPEG/PNG (5 MB) y PDF (10 MB); descarga solo para la mesa de ayuda. Verificar con pruebas la foto entrante, el tipo no permitido (400) y el acceso sin permiso (403).
- [x] 3.6 Implementar notas internas, etiquetas y respuestas rápidas con `{nombre}`, `{tienda}` y `{pedido}` (422 `VARIABLE_SIN_VALOR`). Verificar con pruebas que la nota no se envía y que la respuesta rápida reemplaza las variables.
- [x] 3.7 Agregar el contrato `PedidosWebConsulta` en `compartido`, implementado por tiendaweb. Con él, implementar la ficha del contacto (conversaciones, tickets, ventas, saldo y pedidos) y el vínculo de la conversación con `WEB-000000`. Verificar con pruebas la ficha con pedido y deuda, el pedido mencionado y un número inexistente.
- [x] 3.8 Implementar el horario de atención con tramos, los mensajes de bienvenida y fuera de horario (uno cada 12 horas, automáticos, sin contar como respuesta) y el cierre automático de las `PENDIENTE`. Verificar con pruebas con hora simulada.
- [x] 3.9 Implementar la anonimización irreversible (texto, adjuntos, nombre, teléfono y vínculos) que conserva las métricas. Verificar con una prueba que el mismo teléfono crea después un contacto nuevo.
- [x] 3.10 Documentar en `backend/README.md` el módulo, la conexión del WhatsApp (token permanente, número dedicado, webhook y verificación), la ventana de 24 horas, la bandeja, la asignación, los adjuntos, las respuestas rápidas, el horario y la anonimización.

## 4. Chat web

- [x] 4.1 Agregar el contrato `ChatAtencion` en `compartido` e implementarlo en la mesa de ayuda: disponible, iniciar con token (solo se guarda su hash), enviar, consultar `despuesDe` sin notas internas y vencimiento a los 30 días. Los salientes del chat quedan `ENTREGADO` y pasan a `LEIDO` al consultarse.
- [x] 4.2 Exponer en tiendaweb las rutas públicas del chat con captcha, `Idempotency-Key`, límites por IP, por conversación y minuto, teléfonos bloqueados y 404 `CHAT_NO_DISPONIBLE`, y la indicación `chat` en la tienda pública. Verificar con pruebas el inicio, la respuesta vista por el visitante, la ráfaga (429), el token inválido o vencido y el chat deshabilitado.
- [x] 4.3 Documentar el chat web en la sección de la tienda web y en la de la mesa de ayuda de `backend/README.md`.

## 5. Tickets

- [x] 5.1 Implementar los tickets con número `TK-000001` sin huecos, categorías de la lista `CATEGORIA_TICKET`, prioridades, responsable, vínculos con conversación, contacto, pedido o venta, estados (solución obligatoria, `CERRADO` inmutable), comentarios e historial. Verificar con pruebas la creación desde una conversación, la resolución sin solución (400) y una categoría inactiva.
- [x] 5.2 Implementar el SLA: vencimientos por prioridad configurables, pausa en `EN_ESPERA`, recálculo al cambiar la prioridad, primera respuesta por mensaje o por `EN_PROCESO`, y marca de incumplimiento permanente. Agregar el proceso programado (incumplidos, cierre a los 7 días, conversaciones vencidas y reintento de adjuntos). Verificar con pruebas con hora simulada los plazos de un ticket urgente, la espera de 10 horas y la primera respuesta tardía.
- [x] 5.3 Implementar la fuente de avisos `TICKET_ATENCION`, visible con `MESA_AYUDA:ATENDER`, y la consulta de tickets con filtros y vencidos primero. Verificar con pruebas el ticket vencido en la bandeja de avisos y el filtro "mis vencidos".
- [x] 5.4 Documentar los tickets, el SLA y la fuente de avisos en `backend/README.md`.

## 6. Métricas

- [x] 6.1 Implementar `/api/v1/mesa-ayuda/metricas` (SUPERVISAR) con los indicadores de conversaciones (promedio y mediana, sin mensajes automáticos, porcentaje fuera de horario), de tickets (cumplimiento) y el volumen por día y hora de Lima. Verificar con pruebas los escenarios de la mediana (2, 4 y 30 minutos), el cumplimiento del 80 % y la demanda fuera de horario.
- [x] 6.2 Documentar las métricas en `backend/README.md`.

## 7. Integración

- [x] 7.1 Escribir una prueba de punta a punta con dos usuarios:
  1. conectar y activar el WhatsApp;
  2. un cliente escribe fuera de horario y recibe el mensaje automático;
  3. otro cliente envía el pedido `WEB-000001` y una foto;
  4. el agente toma la conversación, ve la ficha y responde con una respuesta rápida, y el mensaje llega a `LEIDO`;
  5. crea un ticket de reclamo, lo pone en espera y lo resuelve;
  6. un visitante conversa por el chat web;
  7. el supervisor consulta las métricas y anonimiza un contacto.
- [x] 7.2 Actualizar la lista de cambios cubiertos en la sección "Pruebas" de `backend/README.md` y correr la suite completa (`mvn -o test`) sin fallos.
