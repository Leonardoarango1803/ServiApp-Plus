# Tasks

## 1. Espacio reservado de permisos (hallazgo 3)

- [x] 1.1 Que `RolesApi.validarPermisos` rechace con 400 en el campo `permisos` todo permiso que empiece con `PLATAFORMA`, y que `CatalogoPlataforma.crearModulo` rechace el código `PLATAFORMA` con 400 en el campo `codigo`. Verificar con pruebas unitarias de ambos.
- [x] 1.2 Crear el puerto `CatalogoPermisos` (`Set<String> todos()`) en `compartido/api`. Implementarlo en `plataforma/modulos` (consulta directa del catálogo) y usarlo en `RolesServicio.crear/actualizar` vía `ObjectProvider`. Verificar con una prueba de integración: un rol con `VENTAS:BORRAR_TODO` responde 400; uno con permisos reales del catálogo se guarda. Ajustar las pruebas existentes que crean roles con permisos inventados.
- [x] 1.3 Filtrar los permisos `PLATAFORMA*` en `EmisorTokens.acceso` y `EmisorTokens.soporte`, e ignorarlos en `ConfiguracionSeguridad.convertidor` dentro del claim `permisos`. Verificar con una prueba unitaria del convertidor: un JWT con `permisos=["PLATAFORMA:ADMIN"]` y `plataforma=false` no recibe ninguna autoridad `PLATAFORMA`.
- [x] 1.4 Crear la migración de empresa `V1_53__permisos_reservados.sql`, que borra de `rol_permiso` los permisos `PLATAFORMA%`. Actualizar `EsquemaAnterior.ULTIMA` a `"1.53"`. Verificar que las pruebas de respaldo y restauración pasan.
- [x] 1.5 Escribir la prueba de extremo a extremo del escenario "Operador con un permiso de plataforma en su empresa":
  1. Un operador SOPORTE tiene en su empresa un rol con `PLATAFORMA:ADMIN`, insertado directamente en la base.
  2. Selecciona esa empresa.
  3. Recibe 403 en una ruta de plataforma reservada a ADMIN.

## 2. Bloqueo y límite por IP en el registro público (hallazgo 2, y de paso 15, 16 y 31)

- [x] 2.1 Añadir a `UsuarioRepositorio` el `UPDATE` atómico de intentos fallidos y bloqueo. Crear el componente `RegistroIntentos` (`bloqueado`, `registrarFallo` sobre la transacción de quien llama, sin abrir otra, `registrarExito`) y usarlo en `AutenticacionServicio.iniciarSesion`. Verificar que las pruebas de bloqueo del login siguen pasando y que una prueba con 20 intentos en paralelo deja la cuenta bloqueada.
- [x] 2.2 Comprobar la clave antes del registro con `CuentasApi.comprobarClaveDeRegistro`, en su propia transacción sin rollback ante el error, llamada por `RegistroEmpresas.registrar` antes de su transacción: 423 `CUENTA_BLOQUEADA` si está bloqueada, fallo contado y 409 si la clave es incorrecta o la cuenta está inactiva, y reinicio si es correcta. Verificar con una prueba de integración de los escenarios "Registro con la clave equivocada de una cuenta existente", con el contador persistido pese al rollback del registro, y "Registro con la clave correcta de una cuenta existente".
- [x] 2.3 Cambiar `LimitadorSolicitudesIp.shouldNotFilter` para que decida sobre la ruta normalizada con `UrlPathHelper` y cubra `/api/v1/auth/**` y `POST /api/v1/registro`. Verificar con pruebas MockMvc: 429 en el registro al superar el límite, y 429 con `/api/v1/auth/%73esiones` y `/api/v1/registr%6F`.

## 3. Invitación con aceptación por correo (hallazgo 1)

- [x] 3.1 Crear la migración de control `V1_21__seguridad_cuentas.sql`:
  - `auth.usuario.correo_verificado`;
  - `auth.membresia.pendiente`;
  - la tabla `auth.invitacion` con hash único;
  - `plataforma.acceso_soporte.motivo_cierre`, en una migración aparte `V1_22__cierre_soporte.sql` del módulo `plataforma`.

  Mapear las columnas en las entidades. Verificar que la aplicación arranca y que las pruebas existentes pasan.
- [x] 3.2 Crear el puerto `CorreoPlataforma` en `compartido/api` e implementarlo en `notificaciones`, reutilizando `JavaMailSender` y el remitente configurado. Verificar con una prueba unitaria `configurado()` con y sin remitente.
- [x] 3.3 Implementar `CuentasApi.invitar`:
  - una cuenta nueva sin clave utilizable y sin verificar;
  - la membresía pendiente;
  - las invitaciones anteriores del par anuladas;
  - el token aleatorio, del que solo se guarda el hash.

  Implementar también `reenviar` y `cancelar`. Quitar el uso de `obtenerOCrear(..., false)`. Verificar con pruebas unitarias del servicio.
- [x] 3.4 Reescribir `UsuariosEmpresaServicio.invitar`:
  1. 422 `CORREO_NO_CONFIGURADO` antes de crear nada.
  2. Límite del plan con activas más pendientes.
  3. Roles asignados.
  4. Envío del enlace (`app.auth.invitaciones.url-aceptacion` + token) en `afterCommit`.
  5. El evento `MiembroIncorporado` ya no se publica aquí.

  Además:
  - ignorar `claveTemporal` en el controlador;
  - en `cambiarEstado`, 409 al activar una membresía pendiente;
  - en `listar`, mostrar el estado PENDIENTE.

  Añadir `POST` y `DELETE /api/v1/usuarios/{id}/invitacion`. Verificar con pruebas de integración de los escenarios de "Gestión de usuarios de la empresa", con un `CorreoPlataforma` de prueba que captura los enlaces.
- [x] 3.5 Implementar `CuentasApi.aceptarInvitacion` y la ruta pública `POST /api/v1/auth/invitaciones/aceptacion`:
  - el bloqueo de la fila;
  - 410 `INVITACION_NO_VIGENTE` uniforme;
  - la clave nueva obligatoria si el correo no está verificado, con verificación del correo, reinicio del bloqueo y revocación de los tokens de renovación;
  - la activación de la membresía;
  - el evento `MiembroIncorporado`.

  Permitir la ruta en `ConfiguracionSeguridad`. Verificar con pruebas de integración de todos los escenarios de "Aceptación de invitaciones", incluida la asignación a la sede principal al aceptar.
- [x] 3.6 Escribir la prueba de extremo a extremo del hallazgo 1:
  1. La empresa A invita a un correo y alguien acepta con la clave X.
  2. La empresa B invita al mismo correo y el dueño acepta.

  Comprobar que, si la cuenta no estaba verificada, la clave X ya no sirve y las sesiones previas se cerraron. Y que, si estaba verificada, B solo queda activa tras aceptar desde el enlace.
- [x] 3.7 Actualizar el README: el nuevo flujo de invitación, la configuración `spring.mail.*` y `app.auth.invitaciones.*`, el cambio que rompe compatibilidad de `claveTemporal`, las rutas nuevas y el 429/423 del registro.

## 4. Fin de los accesos de soporte al revocar al operador (hallazgo 4, y de paso 38)

- [x] 4.1 Crear el evento `OperadorRevocado(operadorId, motivo)` en `auth`, publicado por `CuentasApi.desactivarOperador` (`OPERADOR_DESACTIVADO`) y por `cambiarRol` cuando el rol cambia (`OPERADOR_CAMBIO_DE_ROL`). Verificar con una prueba unitaria que se publica solo cuando corresponde.
- [x] 4.2 Crear en `plataforma.soporte` el oyente síncrono que cierra todos los accesos abiertos del operador:
  - `cerrar(motivo)` con `motivo_cierre`;
  - el historial `CIERRE` con el motivo;
  - la invalidación de la caché en `afterCommit`.

  Pasar `cerrar` y `revocar` a invalidar en `afterCommit`. Mostrar el motivo en la vista del acceso. Verificar con una prueba de integración de "Operador desactivado con un acceso abierto" y "Operador que cambia de rol".
- [x] 4.3 Añadir `operadorVigente` a `AccesosSoporte.Estado`: activo, operador y con rol ADMIN o SOPORTE. Exigirlo en `FiltroContextoEmpresa` con 401 `ACCESO_SOPORTE_TERMINADO`. Verificar con una prueba de integración de "Token de un operador inactivo sin acceso cerrado", con la cuenta cambiada directamente en la base y la caché vaciada.
- [x] 4.4 Verificar el escenario "La empresa ve el cierre": el listado de accesos de la empresa muestra el acceso cerrado con la fecha y el motivo.

## 5. Verificación final

- [x] 5.1 Ejecutar la suite completa (`mvn -o verify` en `backend`) sin fallos.
- [x] 5.2 Ejecutar `openspec validate corregir-hallazgos-altos-seguridad --strict` sin errores.
- [x] 5.3 Repetir una revisión de diferencias con la skill de auditoría (diff review, un agente, previa aprobación del usuario) sobre los cambios de este cambio. Verificar que los cuatro hallazgos altos ya no se reproducen y que no aparecen hallazgos nuevos.

## Workflow follow-up

- Archivar el cambio con aprobación del usuario y sincronizar las specs `plataforma/autenticacion` y `plataforma/acceso-soporte`.
- Marcar los hallazgos 1–4, 15, 16, 31 y 38 como corregidos en la línea base de la auditoría en la próxima corrida incremental.
