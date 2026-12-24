# Tasks

## 1. Dependencias y migraciones

- [x] 1.1 Agregar `spring-boot-starter-actuator` y `micrometer-registry-prometheus` (versiones del BOM 3.5.16) al `pom.xml` de `app`. Descargarlas una vez con `mvn dependency:resolve` con red. Verificar que `mvn -o -q test-compile -pl app -am` compila sin conexión. Si la descarga falla, detenerse y avisar.
- [x] 1.2 Crear la migración de control en `plataforma`. Verificar que `ParametrosTest` y `AprovisionamientoTest` pasan con la migración aplicada.
  - `parametro_global.minimo` y `parametro_global.maximo` (NUMERIC, opcionales).
  - La semilla protegida `AUDITORIA_RETENCION_MESES` (entero, 12, de 3 a 60).
  - `('CONFIGURACION', 'CONFIGURACION:AUDITORIA')` en `modulo_permiso`.
- [x] 1.3 Crear la migración de empresa en `plataforma/src/main/resources/db/empresa`. Verificar con una prueba que un `UPDATE` y un `DELETE` directos fallan, y que un `DELETE` con `SET LOCAL app.depurando_auditoria = 'on'` funciona.
  - La tabla `auditoria` con sus índices (design D1).
  - Los disparadores que rechazan `UPDATE`, `TRUNCATE` y `DELETE` fuera de la depuración (D2).

## 2. Registro de auditoría

- [x] 2.1 Crear en `compartido.auditoria` la interfaz `RegistroAuditoria` y el ayudante `Cambios` (`de`, `secreto`; solo agrega campos que cambiaron). Verificar con una prueba unitaria de `Cambios`, incluido que un secreto no guarda valores.
- [x] 2.2 Crear en `plataforma.auditoria` la entidad `@Immutable`, su repositorio, el búfer por solicitud y la implementación de `RegistroAuditoria`. Verificar que `ArquitecturaModulosTest` pasa.
  - `accion(...)` agrega al búfer.
  - `sistema(...)` escribe tras el commit en la empresa del contexto.
  - La escritura va en `REQUIRES_NEW` del gestor de la empresa, con `try/catch`, WARN y contador `gestion.auditoria.fallos`.
- [x] 2.3 Crear `FiltroAuditoria` dentro de la cadena con empresa fijada (D4). Agregar `AuditoriaTest` con los escenarios de "Registro automático de escrituras", "Registro detallado" (sin duplicado) y "Falla del registro sin falla de la operación".
  - Escribe las acciones del búfer o un registro `SOLICITUD` en escrituras 2xx y 403.
  - Toma el módulo de `@RequiereModulo`, la IP de `FiltroDireccionCliente` y el actor del token (usuario o soporte con operador y acceso).
  - Excluye las rutas públicas y los webhooks.
- [x] 2.4 Registrar `SESION.INICIADA` al seleccionar empresa en `AutenticacionServicio`, y no al renovar. Verificar con escenarios de "Inicios de sesión en la empresa" en `AuditoriaTest`.

## 3. Acciones detalladas por módulo

- [x] 3.1 `auth`: invitaciones, cambios de roles de usuario, activación y desactivación de membresías (`UsuariosEmpresaServicio`, `InvitacionesServicio`), y creación, edición y borrado de roles (`RolesServicio`). Verificar en `AuditoriaUsuariosTest` el escenario "Cambio de roles de un usuario".
  - Nota: la API no tiene borrado de roles, así que no existe `ROLES.ROL_ELIMINADO`. La aceptación de una invitación es una ruta pública sin usuario y no deja acción detallada.
- [x] 3.2 `plataforma`: parámetros y listas (`ParametrosServicio`, `ListasServicio`), activación de módulos (`ModulosEmpresa`), sedes (`SedesServicio`) y exportaciones de datos (`ExportacionesServicio`). Verificar en `AuditoriaPlataformaTest` el cambio de `MODO_VENTAS` con su valor anterior y nuevo.
- [x] 3.3 `precios`: cambio de precio, precios por sede, lotes, cambios programados y promociones (`PreciosServicio`, `PreciosSedeServicio`, `LotesServicio`, `ProgramadosServicio`). Aplicación programada con actor `SISTEMA` (`PreciosProgramados`). Verificar los escenarios "Cambio de precio" y "Precio programado aplicado".
  - Nota: un lote deja una acción `PRECIOS.LOTE_APLICADO` (con hasta 200 productos en el detalle) en lugar de una por producto; el detalle por producto queda en el historial de precios.
- [x] 3.4 `caja`: apertura y cierre de sesiones, y movimientos de dinero (`SesionesServicio`, `RegistroCajaServicio`, `OperacionesDineroCajaServicio`). `ventas`: anulación (`VentasServicio`). Verificar los escenarios "Anulación de una venta" y el cierre de caja con su sede.
- [x] 3.5 `inventario`: ajustes y traslados (`MovimientosServicio`, `TrasladosServicio`). `reportes`: exportación (`ReportesServicio`). Verificar el escenario "Ajuste de inventario" y la exportación de un reporte.
- [x] 3.6 `pagos` y `mesaayuda`: conexión, desconexión y cambio de credenciales de cuentas de pasarela y canales (`CuentasPasarelaServicio`, `CanalesServicio`), siempre con `Cambios.secreto`. Verificar el escenario "Cambio de credenciales de una pasarela": el registro no contiene ninguna parte de la clave.
- [x] 3.7 Documentar en `backend/README.md` la tabla de códigos de acción por módulo y la regla de los campos secretos.

## 4. Consulta, descarga y retención

- [x] 4.1 Crear `AuditoriaController` con las rutas de listado y detalle (D6). Verificar en `ConsultaAuditoriaTest` los escenarios de "Consulta de la auditoría", "Detalle de un registro" y "Auditoría limitada por sede".
  - `GET /api/v1/registros-auditoria`: filtros por fechas, usuario, módulo, acción, recurso y sede; rango máximo de 92 días y 7 días por defecto; `tamano` hasta 200.
  - `GET /api/v1/registros-auditoria/{registroId}`: nombres resueltos y 404 fuera de las sedes del usuario.
- [x] 4.2 Agregar `GET /api/v1/registros-auditoria/archivo` (CSV de hasta 50 000 filas; si son más, 422 `AUDITORIA_DEMASIADAS_FILAS`) y registrar `AUDITORIA.DESCARGADA` con los filtros. Verificar los escenarios de "Descarga de la auditoría".
- [x] 4.3 Verificar en `AccesoSoporteTest` (o una prueba nueva) los escenarios de `plataforma/acceso-soporte`:
  - un cambio con acceso COMPLETO aparece en la auditoría con el operador y el acceso;
  - una consulta con acceso de LECTURA abierto funciona y queda en el registro del acceso;
  - un token de plataforma sin acceso no obtiene registros.
- [x] 4.4 Validar `minimo` y `maximo` en `TiposDato` y `establecerGlobal` (400 `VALIDACION`). Verificar el escenario "Valor fuera de rango".
- [x] 4.5 Crear `DepuracionAuditoria` (diaria, bandera `app.auditoria.programado`, lotes de 5 000, una empresa fallida no detiene a las demás). Verificar el escenario "Depuración diaria" con registros de 13 y de 11 meses.
- [x] 4.6 Documentar en el README las rutas de auditoría, el permiso `CONFIGURACION:AUDITORIA`, la visibilidad por sede, la vista de soporte y la retención.

## 5. Observabilidad

- [x] 5.1 Configurar Actuator (D8) y verificar en `ObservabilidadTest`, con `@LocalManagementPort`, los escenarios de "Puerto de gestión separado", "Solo sondas y métricas" y "Sondas de vida y disponibilidad".
  - Puerto y dirección de gestión.
  - Solo `health` y `prometheus`; sondas activas.
  - `db` y `mail` desactivados; indicador `control`.
  - Disponibilidad en `REFUSING_TRAFFIC` hasta terminar la migración inicial.
  - Cadena de seguridad de gestión.
  - Para simular la base de control caída, basta un indicador sustituido en la prueba.
- [x] 5.2 Crear `MetricasEmpresa` con contadores, temporizador, contadores en memoria, último error y tope de cardinalidad. Alimentarlo desde `FiltroAuditoria`. Verificar los escenarios "Errores de una empresa" y "Se alcanza el tope" (tope bajo en la prueba).
- [x] 5.3 Pasar `MicrometerMetricsTrackerFactory` a `FuentesDatosEmpresa` por un `ObjectProvider<MetricsTrackerFactory>`, sin Micrometer en `compartido`. Agregar `gestion.aprovisionamiento.pendientes` y `gestion.respaldos.fallidos`. Verificar que `/actuator/prometheus` muestra `hikaricp_connections` del pool de una empresa y el contador de respaldos fallidos tras un respaldo que falla.
- [x] 5.4 Crear `FiltroIdSolicitud` en `compartido.red` (D10) y agregar `idSolicitud` en `ManejadorErrores`, `RespuestaProblema` y los manejadores de seguridad. Verificar los tres escenarios de "Identificador de la solicitud".
  - Nota: se agregó `ManejadorErroresGenerales`: un error inesperado responde 500 `ERROR_INTERNO` con `idSolicitud` y se registra con el MDC; los errores estándar de Spring MVC también llevan `idSolicitud`.
- [x] 5.5 Agregar el MDC `empresa`, `usuario` y `acceso` en `FiltroContextoEmpresa`, configurar `logging.pattern.level` y `logging.structured.format.console: ${LOG_FORMATO:}`, y revisar que ningún log escriba tokens ni `Authorization`. Verificar con una prueba que capture la salida: el error de una empresa lleva solicitud, empresa y usuario, y con `ecs` cada línea es JSON.
- [x] 5.6 Agregar `GET /api/v1/plataforma/empresas/{empresaId}/estado-tecnico` (ADMIN y SOPORTE) (D11). Verificar los escenarios de "Estado técnico de una empresa".
- [x] 5.7 Documentar en el README los puertos y variables (`PUERTO_GESTION`, `GESTION_DIRECCION`, `LOG_FORMATO`), las rutas de sondas y métricas, las métricas propias, la cabecera `X-Id-Solicitud` y la advertencia de no publicar el puerto de gestión.

## 6. Verificación final

- [x] 6.1 Correr la suite completa con `mvn -o verify` y corregir lo que falle.
- [x] 6.2 Hacer una revisión de seguridad del diff con la skill (un agente, con aprobación previa) y corregir lo que se confirme.
- [x] 6.3 `openspec validate auditoria-y-observabilidad --strict` sin errores.
