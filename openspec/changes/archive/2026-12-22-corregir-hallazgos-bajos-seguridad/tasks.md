# Tasks

## 1. Base compartida y migraciones

- [x] 1.1 Crear en `compartido` los helpers `TrasCommit.ejecutar(Runnable)` y `BloqueoTransaccional.tomar(EntityManager, clave)`, que ejecuta `SELECT 1 FROM pg_advisory_xact_lock(hashtextextended(:clave, 0))`. Verificar con una prueba unitaria de `TrasCommit` (con y sin transacción) y con la prueba de concurrencia del grupo 4.
- [x] 1.2 Crear la migración de control `V1_24__membresia_version.sql` en `auth` (`membresia.version INTEGER NOT NULL DEFAULT 0` e `invitacion.nombre VARCHAR(200)`) y mapear los campos en `Membresia` e `Invitacion`. Verificar que `AutenticacionTest` arranca y pasa con la migración aplicada.
- [x] 1.3 Crear `V1_25__ruc_y_limites_publicos.sql` en `plataforma` y verificar que `AprovisionamientoTest` pasa con la migración aplicada:
  - `empresa.ruc_verificado BOOLEAN NOT NULL DEFAULT TRUE` y `empresa.hash_token_registro VARCHAR(64)`;
  - el reemplazo de `ux_empresa_ruc_vigente` por el índice único sobre los RUC verificados;
  - `protegido = TRUE` en los seis parámetros públicos existentes;
  - la inserción protegida de los tres límites del chat y de `TIENDA_WEB_IMAGENES_MINUTO` (600).

## 2. Login e invitaciones (hallazgos 19, 20)

- [x] 2.1 En `AutenticacionServicio.iniciarSesion`, con la cuenta bloqueada, comparar contra `hashFicticio` y lanzar `credencialesInvalidas()` (agregar `RegistroIntentos.bloqueada`). El registro público mantiene `exigirNoBloqueada` y su 423.
- [x] 2.2 Guardar el nombre recibido en `Invitacion.nombre` desde `CuentasApi.invitar`, devolverlo en `InvitacionEmitida` y agregar `CuentasApi.nombreInvitado(usuarioId, empresaId)`. `UsuariosEmpresaServicio.listar` y `usuario` lo muestran para las membresías pendientes, o el correo si el nombre es nulo.
- [x] 2.3 Ajustar las pruebas que esperaban 423 en el login, y agregar pruebas con los escenarios de `plataforma/autenticacion`:
  - una cuenta bloqueada y un correo sin cuenta responden el mismo 401;
  - el registro sigue con 423;
  - la invitación de una cuenta con otro nombre muestra "Ana" hasta aceptar, y después el nombre de la cuenta.

## 3. Versión de la membresía (hallazgos 21, 23)

- [x] 3.1 Agregar el claim `mv` (`UsuarioActual.CLAIM_VERSION_MEMBRESIA`) en `EmisorTokens` para los tokens con `emp` que no son de soporte. Verificar con una prueba que decodifica un token emitido al seleccionar empresa.
- [x] 3.2 Crear `EstadoMembresias` en `auth/seguridad` y agregar su validador al `JwtDecoder` de `ConfiguracionSeguridad`:
  - lee `(activo, version)` por `(usuario, empresa)` con una caché de 10 s;
  - se salta los tokens de soporte y los que no tienen `emp`;
  - un token sin `mv` cuenta como 0;
  - sin membresía activa o con otra versión, falla con `invalid_token`.
- [x] 3.3 En `CuentasApi`:
  - `desactivarMembresia` y `activarMembresia` suben la versión;
  - agregar `subirVersion` y `subirVersiones`, con `UPDATE ... version = version + 1`;
  - vaciar la caché con `TrasCommit`;
  - al desactivar, revocar los tokens de renovación de la empresa con `TokenRenovacionRepositorio.revocarDeUsuarioEnEmpresa`.
- [x] 3.4 Subir la versión después del commit de la empresa en `UsuariosEmpresaServicio.cambiarRoles` y en `RolesServicio.actualizar` (solo si cambian los permisos) y `eliminar`, para todos los usuarios con el rol.
- [x] 3.5 Prueba `MembresiaVigenteTest` con los escenarios de `plataforma/autenticacion`:
  - usuario desactivado con el token vigente: 401 sin registrar la venta;
  - usuario con menos roles: 401;
  - renovación con los permisos nuevos;
  - edición de un rol compartido;
  - token sin versión;
  - renovación revocada en A y vigente en B.

## 4. Límites del plan (hallazgo 22)

- [x] 4.1 Cambiar el puerto a `VerificadorLimites.verificar(recurso, LongSupplier contar)` y que `LimitesPlan` cuente dentro del bloqueo. Actualizar `SedesServicio` (crear y reactivar), `AlmacenesServicio`, `ProductosServicio` y `ModelosServicio`, este último con el bloqueo una vez al inicio de la carga.
- [x] 4.2 En `CuentasApi.invitar` y `activarMembresia`, tomar el bloqueo `LIMITE:USUARIOS:<empresaId>`, contar las membresías activas y pendientes, y llamar al `LongConsumer` que recibe de `UsuariosEmpresaServicio` antes de crear o activar.
- [x] 4.3 Prueba `LimitesConcurrentesTest` con los escenarios de `plataforma/planes-modulos`:
  - 5 sedes en paralelo con 1 lugar libre: se crea una sola;
  - 4 invitaciones en paralelo con 1 lugar libre: se crea una sola;
  - las pruebas de límites que ya existen siguen pasando.

## 5. RUC verificado y estado del registro (hallazgos 24, 25)

- [x] 5.1 En `Empresa` y `Repositorios`, agregar `rucVerificado`, `hashTokenRegistro` y `existsByRucAndRucVerificadoTrueAndEstadoNot`. `registrarPublico` crea con el RUC sin verificar y `registrar` (plataforma) con el RUC verificado. Los dos rechazan con 409 solo ante un RUC verificado.
- [x] 5.2 Agregar `POST /api/v1/plataforma/empresas/{empresaId}/verificacion-ruc` (ADMIN, VENTAS): 409 `RUC_VERIFICADO_EN_OTRA`, incluida la violación del índice único, y una entrada en el historial de la empresa.
- [x] 5.3 Agregar `GET /api/v1/plataforma/ruc-repetidos` (ADMIN, VENTAS, SOPORTE).
- [x] 5.4 Emitir `tokenEstado` en `registrarPublico`, en la respuesta `RegistroAceptado`. `GET /registro/{empresaId}/estado` exige `X-Token-Registro`, compara la huella en tiempo constante, responde 404 `REGISTRO_NO_ENCONTRADO` en todos los casos de rechazo y devuelve `EN_PROCESO`, `LISTA` o `FALLIDA` con el mensaje fijo. Agregar la cabecera a CORS si la configuración enumera las permitidas.
- [x] 5.5 Pruebas `RucVerificadoTest` y `EstadoRegistroTest` con los escenarios de `plataforma/aprovisionamiento-empresas`. Ajustar las pruebas que consultan el estado sin token o esperan `PENDIENTE`/`ACTIVA`.

## 6. Parámetros (hallazgos 26, 35, 40)

- [x] 6.1 En `ParametrosServicio.consultar`, llamar a `sedes.resolver(sedeId)` cuando `sedeId` no es nulo. En `historial`, filtrar por `sedes.accesibles()` si el usuario no tiene `accesoTotal`.
- [x] 6.2 Pasar a cambiar el valor global las pruebas que apagan `CAPTCHA_OBLIGATORIO` o suben los límites públicos por empresa.
- [x] 6.3 Pruebas con los escenarios de `plataforma/parametros`:
  - consulta de una sede ajena: 403;
  - historial filtrado y completo;
  - 422 `PARAMETRO_PROTEGIDO` en `TIENDA_WEB_SEGUIMIENTO_HORA` y `CAPTCHA_OBLIGATORIO`;
  - conflicto al crear `TIENDA_WEB_CHAT_MENSAJES_MINUTO`;
  - un valor propio anterior deja de aplicarse.

## 7. Tienda web pública (hallazgos 27, 29, 30)

- [x] 7.1 En `LimitadorPublico`:
  - reemplazar `seguimientoPermitido` y `seguimientoFallido` por `intentoSeguimiento` (descuenta antes) y `devolverIntento` (`addTokens(1)`), y usarlos en `PedidosPublicosServicio.verificado`;
  - agregar `imagen(ip)`, con la cubeta "I" y `TIENDA_WEB_IMAGENES_MINUTO`.
- [x] 7.2 En `TiendaPublicaController`:
  - `foto`, `logo`, `banner` e imagen de campaña llaman a `limitador.imagen`;
  - seguimiento, cancelación y retorno del pago llaman a `limitador.consulta`.
- [x] 7.3 En `PedidosPublicosServicio.retornoPago`, consultar a la pasarela a lo sumo una vez cada 30 s por `cobroId`, con una caché Caffeine y `putIfAbsent`.
- [x] 7.4 Pruebas con los escenarios de `tienda/proteccion-tienda-web` y `tienda/pagos-en-linea`:
  - ráfaga de 50 seguimientos en paralelo: a lo sumo 10 comparan;
  - código correcto sin gastar intentos;
  - retornos de pago repetidos con una sola consulta a la pasarela simulada, y otra consulta a los 31 s (con reloj o caché inyectable);
  - 429 en la imagen 601 con el catálogo aún disponible;
  - 429 en el retorno 121.

## 8. Sedes, disco y errores (hallazgos 32, 33, 37)

- [x] 8.1 `SedesServicio.invalidar` usa `TrasCommit` y la caché baja a 10 s. Prueba con el escenario "Sede quitada con una consulta en curso" de `plataforma/acceso-sedes`: lectura concurrente antes del commit y 403 después.
- [x] 8.2 Crear `CarpetaPrivada` en `compartido` con la función pura `problemas(esEnlace, esDelServicio, permisos)` y `preparar(Path)`. Usarla en los constructores de `AlmacenRespaldosDisco` y `AlmacenArchivosDisco`, y crear subcarpetas (0700) y archivos (0600) con atributos POSIX. Pruebas unitarias de `problemas` y una prueba de que en Windows se arranca con aviso.
- [x] 8.3 `ManejadorErrores.malformado` responde el texto fijo con la propiedad `campo`, y registra `e.getMessage()` en DEBUG. Pruebas con los escenarios de `plataforma/rutas-api`: enum inexistente, JSON roto y `sedeId=abc`.

## 9. Documentación y verificación

- [x] 9.1 Actualizar `backend/README.md`:
  - **BREAKING:** login sin 423; `tokenEstado` y `X-Token-Registro`.
  - Versión de la membresía y 401 al cambiar roles.
  - RUC verificado y rutas de plataforma.
  - Parámetros públicos protegidos y `TIENDA_WEB_IMAGENES_MINUTO`.
  - Carpetas privadas y fallo al arrancar.

  Verificar que cada ruta y variable mencionada existe en el código.
- [x] 9.2 Correr las pruebas focalizadas de cada grupo y luego la suite completa (`mvn -o verify`), sin otra suite en paralelo.
- [x] 9.3 Hacer una revisión de diferencias de seguridad del cambio (skill security-audit, con un agente y previa aprobación) y corregir lo que confirme.
- [x] 9.4 `openspec validate corregir-hallazgos-bajos-seguridad --strict` sin errores.

## Workflow follow-up

- Archivar el cambio y sincronizar sus specs cuando el usuario lo apruebe.
