# Design

## Context

Ver `proposal.md` para el porqué. Lo que hoy existe y condiciona el enfoque:

- **Contexto de empresa.** `FiltroContextoEmpresa` (`plataforma`) corre después de Spring Security, valida el token, fija `ContextoEmpresa` y, si el token es de soporte, escribe cada solicitud en `acceso_soporte_registro`.
- **Sedes.** La sede no viaja por solicitud: va en el cuerpo de cada operación (`sedeId`), y `SedeConsulta.accesibles()` dice qué sedes ve el usuario.
- **Historiales existentes.** `empresa_evento` es el historial de la empresa para los operadores, en control. `parametro_historial`, `producto_precio_historial` y `reporte_diario_historial` son historiales puntuales en la base de la empresa. Ninguno es un registro general de acciones.
- **Permisos.** Los permisos salen de `plataforma.modulo_permiso`. `SincronizadorModulos` le da al rol de sistema todos los permisos de los módulos contratados. Un token de soporte lleva esos mismos permisos menos `EXCLUIDOS_SOPORTE`.
- **Pools por empresa.** Los crea `FuentesDatosEmpresa` (`compartido`) y los cierra por inactividad. `compartido` no depende de Micrometer.
- **Errores.** Los arman `ManejadorErrores.problema`, `RespuestaProblema.escribir` (filtros) y los manejadores de seguridad de `ConfiguracionSeguridad`.
- **Logs.** Usan el formato por defecto de Spring Boot, sin MDC.
- **Tareas programadas.** Son `@Scheduled` con una bandera `app.<modulo>.programado`.
- **Dependencias.** El proyecto usa Spring Boot 3.5.16. La caché local solo tiene Actuator 3.3.5, que no sirve. El usuario aprobó descargar Actuator y el registro Prometheus del BOM 3.5.16.

## Goals / Non-Goals

**Goals:**
- Un único punto de registro que usen todos los módulos, sin que cada módulo conozca la tabla ni la base.
- La auditoría no puede tumbar ni ralentizar de forma visible una operación del usuario.
- Métricas por empresa con cardinalidad acotada.
- Gestión inaccesible desde internet por defecto.

**Non-Goals:**
- Garantía transaccional estricta entre el cambio y su registro (ver Riesgos).
- Proteger la auditoría frente a quien administra la base de datos. El disparador solo protege frente a errores de la aplicación.
- Agregar métricas entre instancias. Eso lo hace Prometheus.

## Decisions

### D1. Tabla `auditoria` en la base de cada empresa
Columnas:
- `id`, `fecha`;
- `actor` (`USUARIO`, `SOPORTE`, `SISTEMA`), `usuario_id`, `operador_id`, `acceso_soporte_id`;
- `tipo` (`SOLICITUD` o `ACCION`), `modulo`, `accion`, `recurso_tipo`, `recurso_id`, `sede_id`;
- `metodo`, `ruta`, `estado_http`, `ip`, `id_solicitud`;
- `cambios JSONB` (lista de `{campo, antes, despues}` o `{campo, secreto: true}`), `detalle JSONB`.

Índices:
- `(fecha DESC)`;
- `(usuario_id, fecha DESC)`;
- `(modulo, fecha DESC)`;
- `(sede_id, fecha DESC)`;
- `(recurso_tipo, recurso_id)`.

Migración en `plataforma/src/main/resources/db/empresa`.

- **Por qué en la empresa y no en control:** el aislamiento por empresa ya es la regla, el registro viaja con los respaldos y se borra con la baja, y no crece una tabla compartida.
- **Alternativa descartada:** una tabla única en control con `empresa_id`. Mezcla datos de empresas y complica la baja y la restauración.

### D2. Inmutabilidad por disparador
- Un disparador `BEFORE UPDATE OR DELETE` rechaza la sentencia. La excepción es un `DELETE` con la variable de sesión `app.depurando_auditoria = 'on'`, que la depuración fija con `SET LOCAL` dentro de su transacción.
- Un disparador `BEFORE TRUNCATE` también rechaza.
- La entidad JPA es `@Immutable`.
- **Alternativa:** quitar permisos de UPDATE y DELETE a un rol de base aparte. Exige otro usuario de base por empresa y cambiar el aprovisionamiento; no compensa.

### D3. API de registro en `compartido`, implementación en `plataforma`
`compartido.auditoria.RegistroAuditoria` es una interfaz con:
- `accion(modulo, accion, recursoTipo, recursoId, sedeId, cambios, detalle)`;
- `sistema(...)`, para tareas programadas.

`compartido.auditoria.Cambios` es un ayudante para armar los cambios:
- `Cambios.de(campo, antes, despues)` solo agrega el campo si cambió;
- `Cambios.secreto(campo, cambio)` registra el campo como cambiado, sin sus valores.

La implementación vive en `plataforma.auditoria`. Así `auth` y los módulos de `tienda` la usan sin depender de `plataforma`, que es la regla de Modulith.

### D4. Captura al final de la solicitud con un búfer por solicitud
Un filtro `FiltroAuditoria` (en `plataforma`, dentro de la cadena de `FiltroContextoEmpresa`, es decir con la empresa ya fijada) hace esto:
1. Abre un búfer en un `ThreadLocal`.
2. Ejecuta la cadena.
3. Al volver, si el método es de escritura y el código es 2xx o 403, escribe:
   - las acciones del búfer, completadas con el actor, el método, la ruta, el código, la IP y el id de solicitud;
   - o, si el búfer está vacío, un registro `SOLICITUD` con el módulo del controlador (`@RequiereModulo`) y la ruta real.

Detalles:
- **Escritura.** En una transacción nueva del gestor de la empresa (`REQUIRES_NEW` vía `TransactionTemplate`), dentro de un `try/catch`: un error va al log en WARN con empresa e id de solicitud y suma a la métrica `gestion.auditoria.fallos`.
- **Por qué al final y no en la transacción del negocio:** solo así se conoce el código de respuesta y se evita un registro detallado de una operación que luego falló. Además, un solo punto escribe para todos los módulos.
- **Alternativa descartada:** escribir dentro de la transacción del negocio. Garantiza atomicidad, pero obliga a cada servicio a manejar la transacción de auditoría y no sirve para los 403.
- **Sin solicitud** (tareas programadas): `sistema(...)` escribe con `TrasCommit.ejecutar` en la base de la empresa del `ContextoEmpresa` activo.
- **Inicio de sesión.** `AutenticacionServicio.seleccionarEmpresa` llama a la API dentro de `ContextoEmpresa.ejecutarComo(empresa)` con escritura inmediata. La ruta `/api/v1/auth/...` no pasa por `FiltroAuditoria`.

### D5. Acciones detalladas por módulo
Cada servicio de la lista de la spec llama a `accion(...)` en el mismo método que hace el cambio. Lee el estado anterior que ya carga para validar y no hace consultas extra. Los códigos son `MODULO.VERBO_PARTICIPIO` en mayúsculas, como `PRECIOS.PRECIO_CAMBIADO`, `VENTAS.VENTA_ANULADA` o `USUARIOS.ROLES_CAMBIADOS`. Se documentan en el README en una tabla.

Campos secretos:
- credenciales de pasarelas;
- tokens de canales;
- secretos de captcha.

Estos siempre usan `Cambios.secreto`.

### D6. Consulta
`plataforma.web.AuditoriaController` con `@RequiereModulo(CONFIGURACION)` y `hasAuthority('CONFIGURACION:AUDITORIA')`.
- **Paginación** por `pagina` y `tamano` (máximo 200).
- **Filtro de sedes.** Si `accesibles()` devuelve un conjunto, la consulta agrega `sede_id IN (…)`, que excluye los registros sin sede.
- **Detalle.** Resuelve los nombres en lote: usuarios con `CuentasApi` y operadores con su repositorio de control. Si no hay nombre, devuelve solo el id.
- **CSV.** Usa el `exportacion` de `compartido`. Primero cuenta y, si pasa de 50 000 filas, responde 422 `AUDITORIA_DEMASIADAS_FILAS`. Luego escribe por flujo.
- **Soporte.** El token de soporte ya lleva `CONFIGURACION:AUDITORIA`, porque el permiso es del módulo CONFIGURACION y no está en `EXCLUIDOS_SOPORTE`. Su consulta ya queda en `acceso_soporte_registro` por `FiltroContextoEmpresa`. Un token de plataforma sin acceso no tiene empresa, y la ruta de auditoría no existe bajo `/api/v1/plataforma`. No hace falta código extra; lo cubren las pruebas.

### D7. Retención
- `parametro_global` gana las columnas opcionales `minimo` y `maximo` (NUMERIC). `TiposDato.validar` las aplica en `establecerGlobal` y responde 400 `VALIDACION` si el valor queda fuera de rango.
- Semilla: `AUDITORIA_RETENCION_MESES` = 12, tipo entero, protegido, de 3 a 60.
- `DepuracionAuditoria` (`@Scheduled`, 03:30 hora de Lima, bandera `app.auditoria.programado`) recorre las empresas con base sana. En cada una borra en lotes de 5 000 con `SET LOCAL app.depurando_auditoria = 'on'`. Si una empresa falla, se registra en el log y sigue con la siguiente.

### D8. Actuator en un puerto propio
Dependencias:
- `spring-boot-starter-actuator`;
- `micrometer-registry-prometheus`, en `app`.

Configuración:
- `management.server.port: ${PUERTO_GESTION:8081}`;
- `management.server.address: ${GESTION_DIRECCION:127.0.0.1}`;
- `management.endpoints.access.default: none`;
- solo `health` y `prometheus` en lectura, y `exposure.include: health,prometheus`;
- `management.endpoint.health.probes.enabled: true`.

Indicadores de salud:
- Se desactivan los indicadores automáticos de `db` y `mail`, para no tocar bases de empresa ni SMTP.
- La disponibilidad (`readiness`) usa `readinessState` y un indicador propio `control`, que hace `select 1` en la base de control.
- La migración inicial publica `AvailabilityChangeEvent` en `REFUSING_TRAFFIC` hasta terminar.

La cadena de seguridad de gestión (`EndpointRequest.to(health, prometheus)`) se abre sin autenticación: la protege que no sea alcanzable.
- **Alternativa descartada:** autenticar las métricas con un token. Lo evaluamos y queda para cuando haya un despliegue que lo exija; por defecto el puerto escucha solo en local.

### D9. Métricas por empresa
`plataforma.observabilidad.MetricasEmpresa` registra:
- `gestion.empresa.solicitudes` (contador; etiquetas `empresa` y `resultado`: `ok`, `cliente`, `servidor`);
- `gestion.empresa.latencia` (temporizador, sin histograma).

Funcionamiento:
- Lo alimenta el mismo `FiltroAuditoria`, en todas las solicitudes con empresa, también las lecturas.
- Guarda en memoria, por empresa, los contadores desde el arranque y el último error 5xx (fecha, ruta e id de solicitud) para el estado técnico.
- **Tope de cardinalidad:** `MeterFilter.maximumAllowableTags("gestion.empresa", "empresa", app.observabilidad.max-empresas (500), deny())`.

Pools:
- `FuentesDatosEmpresa` acepta un `MetricsTrackerFactory` de Hikari opcional (`ObjectProvider`). `plataforma` le pasa `MicrometerMetricsTrackerFactory`.
- Hikari publica `hikaricp.connections.*` con la etiqueta `pool` = `empresa-<id>` y quita sus medidores al cerrar el pool.
- `compartido` sigue sin depender de Micrometer.

Procesos internos:
- `gestion.aprovisionamiento.pendientes` (indicador que consulta la cola cada 60 s, en caché);
- `gestion.respaldos.fallidos` (contador);
- `gestion.auditoria.fallos` (contador).

### D10. Id de solicitud y logs
`compartido.red.FiltroIdSolicitud`, de máxima prioridad:
1. Toma `X-Request-Id` si `FiltroDireccionCliente` reconoce al remitente como proxy confiable y cumple `^[A-Za-z0-9-]{8,64}$`. Si no, genera un UUID.
2. Lo pone en el MDC `solicitud` y en la cabecera `X-Id-Solicitud`.
3. Lo limpia al final.

Además:
- `FiltroContextoEmpresa` agrega al MDC `empresa`, `usuario` y `acceso`.
- `ManejadorErrores.problema`, `RespuestaProblema.escribir` y los manejadores de seguridad agregan `idSolicitud` leyendo el MDC.
- El formato JSON usa el soporte nativo de Spring Boot: `logging.structured.format.console: ${LOG_FORMATO:}`. Con `ecs` o `logstash` sale en JSON; vacío deja el texto.
- En el texto, `logging.pattern.level` agrega `[%X{solicitud:-}] emp=%X{empresa:-} usr=%X{usuario:-}`.
- Se revisa que ningún log escriba la cabecera `Authorization` ni tokens.

### D11. Estado técnico
`GET /api/v1/plataforma/empresas/{empresaId}/estado-tecnico`, con roles ADMIN y SOPORTE, en `PlataformaController`. Arma:
- `EstadoEmpresas` (estado, base, mantenimiento);
- `empresa_esquema` (versión);
- el pool desde `FuentesDatosEmpresa` (abierto, activas, ociosas);
- los contadores de `MetricasEmpresa`, con `"alcance": "INSTANCIA"` y la hora de arranque;
- el último `respaldo` en control.

Si la base no responde, los datos de esa parte vuelven como no disponibles, igual que en la ficha.

## Risks / Trade-offs

- [El cambio queda guardado pero su registro se pierde si la instancia cae entre el commit y la escritura de la auditoría, o si la escritura falla] → Se acepta. Lo deja visible la métrica `gestion.auditoria.fallos` y el WARN con el id de la solicitud. Si se vuelve un problema, el siguiente paso es la bandeja de salida transaccional.
- [Una inserción más por escritura] → Es una fila pequeña con índices acotados. Las lecturas no escriben auditoría.
- [Un servicio olvida su llamada detallada] → Queda igual el registro automático de la solicitud. Las pruebas por módulo verifican cada acción de la lista.
- [Cardinalidad de métricas con muchas empresas] → Tope configurable. Las series de pool se retiran al cerrar el pool.
- [El puerto de gestión se publica por error] → Escucha en `127.0.0.1` por defecto y solo expone salud y métricas, sin datos de empresas ni secretos. El README advierte que no se debe publicar.
- [La dependencia nueva requiere red una vez] → Se descarga con `mvn dependency:resolve` y luego se trabaja con `-o`. Si la descarga falla, se detiene la tarea y se avisa; no hay plan sin dependencia.
- [Un usuario con acceso a la base puede quitar el disparador] → Está fuera del modelo de amenaza: el disparador protege frente a errores de la aplicación.

## Migration Plan

1. Descargar las dependencias nuevas una vez con red.
2. Las migraciones de control (permiso, parámetro y rango) y de empresa (tabla y disparadores) corren solas al arrancar y al aprovisionar.
3. `SincronizadorModulos` da `CONFIGURACION:AUDITORIA` al rol de sistema de cada empresa en la sincronización de arranque. Se verifica en una prueba.
4. Despliegue: definir `PUERTO_GESTION` y `GESTION_DIRECCION` (por ejemplo `0.0.0.0` dentro de una red privada de contenedores), apuntar Prometheus a `/actuator/prometheus` y las sondas a `/actuator/health/liveness` y `/actuator/health/readiness`.
5. Reversión: quitar las dependencias y las rutas. La tabla `auditoria` puede quedarse sin efectos.

## Open Questions

- El horario exacto de la depuración. 03:30 no choca con los respaldos programados, pero se puede ajustar sin cambiar specs.
