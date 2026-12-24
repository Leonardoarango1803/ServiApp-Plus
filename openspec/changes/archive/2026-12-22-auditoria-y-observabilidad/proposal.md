# Proposal

## Why

Hoy una empresa no puede saber quién cambió un precio, anuló una venta, ajustó stock o dio permisos a un usuario: solo quedan columnas sueltas de "modificado por" y algunos historiales de tablas puntuales. La plataforma tampoco tiene forma estándar de saber si una instancia está viva, cuánto trabaja cada empresa ni qué empresa está fallando: los logs son texto sin empresa ni usuario, y no hay métricas ni sondas de salud.

La hoja de ruta lo dejó como "auditoría consultable y observabilidad por empresa", y el cambio de multi-sede lo puso como el siguiente paso porque la auditoría necesita saber en qué sede ocurrió cada acción. Con los módulos de operación, la seguridad y las sedes listos, ya se puede registrar cada acción con su contexto completo.

## What Changes

- **Registro de auditoría por empresa**, guardado en la base de cada empresa (viaja con sus respaldos y se borra con ella):
  - **Registro automático**: toda escritura exitosa de un usuario o de soporte sobre la API de la empresa queda con fecha, usuario, operador y acceso de soporte si los hay, método, ruta, recurso, código de respuesta e IP. También los rechazos por permisos (403).
  - **Registro detallado**: las acciones sensibles agregan su acción con nombre propio, el recurso, la sede y el antes y después de los campos que cambian. Son: usuarios, roles e invitaciones; parámetros y listas; módulos; sedes; precios y promociones; cierre y movimientos de caja; anulaciones de ventas; ajustes y traslados de inventario; exportaciones de datos y de reportes; conexión de pasarelas y canales. Las credenciales, claves y tokens nunca se guardan: se registran como cambiados.
  - Los inicios de sesión en la empresa y la aplicación programada de cambios de precio también se registran. Lo segundo queda con actor `SISTEMA`.
  - El registro es de solo lectura: no hay API para editarlo y la base rechaza modificarlo. Solo la depuración por antigüedad puede borrar.
- **Consulta de la auditoría**, con el permiso nuevo `CONFIGURACION:AUDITORIA`:
  - Listado paginado filtrable por fechas, usuario, módulo, acción, recurso y sede.
  - Detalle con el antes y el después.
  - Descarga CSV de un rango acotado; la propia descarga queda registrada.
  - Un usuario limitado a algunas sedes solo ve los registros de sus sedes.
  - Soporte ve la auditoría solo con un acceso abierto sobre esa empresa, y esa consulta queda en el registro del acceso.
- **Retención**: parámetro global protegido `AUDITORIA_RETENCION_MESES` (por defecto 12; mínimo 3, máximo 60). Una tarea diaria borra lo más antiguo en cada empresa.
- **Observabilidad** con Spring Boot Actuator y Micrometer 3.5.16 (dependencias nuevas, se descargan una vez):
  - Sondas de vida y de disponibilidad en un puerto de gestión separado que por defecto solo escucha en la máquina local.
  - Métricas en formato Prometheus, con métricas por empresa: solicitudes, errores, latencia y conexiones del pool. La cantidad de empresas distintas en las métricas tiene un tope.
  - Métricas de procesos internos: cola de aprovisionamiento, respaldos fallidos y fallos al escribir la auditoría.
- **Logs estructurados**: cada línea lleva empresa, usuario, acceso de soporte e identificador de la solicitud. El formato JSON (ECS) se activa por configuración.
  - Cada respuesta devuelve la cabecera `X-Id-Solicitud`, y los errores incluyen `idSolicitud`, para que soporte encuentre la solicitud en los logs.
  - Un `X-Request-Id` entrante solo se acepta si viene de un proxy confiable y tiene un formato válido.
- **Estado técnico de una empresa en el backoffice**: su base y versión de esquema, su pool de conexiones, sus solicitudes y errores desde el arranque de la instancia, su último error y su último respaldo.

## Capabilities

### New Capabilities
- `plataforma/auditoria`: registro inmutable de las acciones hechas en cada empresa (automático y detallado), su consulta con permisos por sede y soporte, la descarga y la retención.
- `plataforma/observabilidad`: sondas de salud, métricas por empresa, logs estructurados con identificador de solicitud y estado técnico de cada empresa para los operadores.

### Modified Capabilities
- `plataforma/acceso-soporte`: los cambios y consultas de un acceso de soporte quedan también en la auditoría de la empresa con el operador y el acceso, y la auditoría solo se puede ver con un acceso abierto.

## Impact

- **Código**:
  - Nuevo paquete `plataforma.auditoria`: filtro de captura, servicio de registro, consulta y depuración.
  - API de registro en `compartido`, que usan los servicios de `auth`, `plataforma` y los módulos de `tienda` para las acciones detalladas.
  - Nuevo paquete `plataforma.observabilidad`: métricas por empresa y estado técnico.
  - Contexto de logs en los filtros existentes.
- **Bases de datos**:
  - Nueva tabla `auditoria` en cada base de empresa, con protección contra modificación.
  - En control: nuevo parámetro global protegido y el permiso `CONFIGURACION:AUDITORIA` en el módulo CONFIGURACION. El rol administrador lo recibe al sincronizar los módulos.
- **API**:
  - Nuevas rutas: `GET /api/v1/registros-auditoria`, `GET /api/v1/registros-auditoria/{registroId}`, `GET /api/v1/registros-auditoria/archivo` y `GET /api/v1/plataforma/empresas/{empresaId}/estado-tecnico`.
  - Nueva cabecera `X-Id-Solicitud` en todas las respuestas.
  - Nuevo campo `idSolicitud` en las respuestas de error. Es aditivo, no rompe a los clientes.
- **Dependencias**:
  - `spring-boot-starter-actuator` y `micrometer-registry-prometheus`, versiones del BOM de Spring Boot 3.5.16. Hay que descargarlas una vez con red; después se compila sin conexión.
- **Despliegue**:
  - Nuevo puerto de gestión (`PUERTO_GESTION`, por defecto 8081) y su dirección (`GESTION_DIRECCION`, por defecto `127.0.0.1`). No se debe publicar hacia internet.
  - Nueva variable `LOG_FORMATO` para el formato de los logs.
- **Rendimiento**: una inserción extra por escritura en la base de la empresa, al terminar la solicitud. Si falla, se registra en el log y en una métrica, pero no falla la operación del usuario.
- **Fuera de alcance**:
  - Auditoría de lecturas comunes de los usuarios. Las de soporte ya quedan en su registro.
  - Trazas distribuidas (OpenTelemetry).
  - Alertas y paneles. Prometheus y Grafana quedan del lado de la infraestructura.
  - Envío de logs a un servicio externo.
  - Incluir la auditoría en la exportación de datos de la empresa. Sí va en los respaldos.
  - El frontend.
