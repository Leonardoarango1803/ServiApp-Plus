# Design

## Context

- **Hallazgos:** ver `proposal.md`. La numeración es la del informe de la auditoría, corrida 1.
- **Estado actual:**
  - **Login:** `AutenticacionServicio.iniciarSesion` llama a `RegistroIntentos.exigirNoBloqueada`, que lanza 423 `CUENTA_BLOQUEADA` antes de comparar la clave. `CuentasApi` (registro público) usa el mismo método.
  - **Invitaciones:** `CuentasApi.invitar` reutiliza la cuenta existente y `emitir` devuelve `u.getNombre()`. `UsuariosEmpresaServicio.listar` muestra `c.nombre()` también para las membresías pendientes. `auth.invitacion` no guarda el nombre que escribió quien invita.
  - **Tokens de empresa:** llevan `emp` y `permisos`, y duran 15 minutos. `FiltroContextoEmpresa` revisa el acceso de soporte y el estado de la empresa, pero no la membresía. `renovar` sí la vuelve a leer.
    - El cambio de los medios agregó `EstadoOperadores`: un validador del `JwtDecoder` con caché Caffeine de 10 s, que se vacía tras el commit.
    - Los tokens de renovación guardan `empresaId`.
    - Las membresías viven en la base de control y los roles en la base de cada empresa.
  - **Límites del plan:** `VerificadorLimites.verificar(recurso, cantidad)` compara una cantidad que el llamador ya contó. Lo llaman:
    - `UsuariosEmpresaServicio` (`invitar` y la reactivación), que cuenta y crea en transacciones de control distintas;
    - `SedesServicio`, `AlmacenesServicio`, `ProductosServicio` y `ModelosServicio`, en la base de la empresa.
  - **RUC:** `ux_empresa_ruc_vigente` es un índice único sobre `ruc`, con `estado <> 'ELIMINADA'` (V1_19). `RegistroEmpresas` usa `existsByRuc` tanto en el registro público como en el de la plataforma.
  - **Estado del registro:** `GET /api/v1/registro/{empresaId}/estado` es `permitAll` y devuelve `estado`, `creadoEn` y `error`. `Empresa` tiene `activadaEn`.
  - **Parámetros:** `ParametrosServicio.cargar` ignora los valores propios de un parámetro global protegido. `establecer` rechaza los protegidos con 422 `PARAMETRO_PROTEGIDO`, y `crear` rechaza un código que ya existe como global.
    - Los límites `TIENDA_WEB_*` y `CAPTCHA_OBLIGATORIO` se sembraron con `protegido = FALSE` (V1_15).
    - Los tres límites del chat no tienen fila global: se leen con valores por defecto en el código.
    - `consultar` no revisa la sede y `historial` devuelve los cambios de todas las sedes.
  - **Tienda web:** `LimitadorPublico.seguimientoPermitido` solo lee los tokens disponibles, y `seguimientoFallido` descuenta después de comparar. `TiendaPublicaController` no llama a `limitador.consulta` en `foto`, `logo`, `banner`, seguimiento, cancelación ni retorno del pago. `PedidosPublicosServicio.retornoPago` consulta a la pasarela en cada llamada.
  - **Sedes:** `SedesServicio.invalidar` vacía la caché (5 min) dentro de la transacción, antes del commit. `AccesosSoporte` y `EstadoOperadores` ya invalidan tras el commit, cada uno con su copia del mismo patrón.
  - **Disco:** `AlmacenRespaldosDisco` y `AlmacenArchivosDisco` usan `${java.io.tmpdir}/...` por defecto, `Files.createDirectories` y `Files.newOutputStream`, todo con los permisos por defecto.
  - **Errores:** `ManejadorErrores.malformado` concatena `e.getMessage()`.
- **Restricciones:**
  - Sin dependencias Maven nuevas.
  - `auth` no depende de `plataforma`, y los puertos viven en `compartido/api`.
  - Las migraciones de control siguen la numeración compartida, desde V1_24.
  - Las pruebas corren en Windows.

## Goals / Non-Goals

**Goals:**
- Cerrar los hallazgos bajos 19 al 27, 29, 30, 32, 33, 35, 37 y 40 (además del resto del 20), cada uno con una prueba que reproduzca el ataque del informe.
- Un solo patrón para invalidar las cachés tras el commit, que usen el código nuevo y `SedesServicio`.

**Non-Goals:**
- Sincronizar cachés entre nodos. El retraso máximo entre nodos queda en 10 s.
- Mostrar en la tienda pública que un RUC no está verificado, o impedir que una empresa sin verificar publique su tienda.
- Verificar el RUC contra SUNAT.
- Exigir directorios explícitos en la configuración. Se mantienen los valores por defecto y se aseguran.
- Ajustar los permisos de los archivos que ya existen en disco. Basta con cerrar la carpeta raíz.

## Decisions

### 1. Login bloqueado como credenciales inválidas (19)
`RegistroIntentos` suma `bloqueada(Usuario)`. En `iniciarSesion`, una cuenta bloqueada hace la comparación ficticia con `hashFicticio`, para gastar el mismo tiempo, y lanza `credencialesInvalidas()`. `CuentasApi` (registro público) sigue usando `exigirNoBloqueada`, que responde 423.
- **Alternativa descartada: simular el bloqueo de los correos sin cuenta.** Exige guardar en memoria un estado por cada correo inventado, y ese estado no se comparte entre nodos.

### 2. Nombre de la invitación (20)
La migración agrega `auth.invitacion.nombre`. `CuentasApi.invitar` guarda ahí el nombre recibido y `InvitacionEmitida.nombre` lo devuelve. El correo de la invitación saluda con ese nombre.

Para una membresía pendiente, `UsuariosEmpresaServicio.listar` y `usuario` muestran el nombre de la última invitación abierta, que entrega un método nuevo `CuentasApi.nombreInvitado(usuarioId, empresaId)`. Al aceptar, se muestra `c.nombre()`.

Las invitaciones anteriores al cambio tienen `nombre` nulo. Mientras sigan pendientes, se muestra el correo en su lugar.

### 3. Versión de la membresía (21, 23)
- **Datos:** `auth.membresia.version INTEGER NOT NULL DEFAULT 0`.
- **Token:** `EmisorTokens` agrega el claim `mv` (`UsuarioActual.CLAIM_VERSION_MEMBRESIA`) cuando el token lleva `emp` y no es de soporte.
- **Validador:** `EstadoMembresias`, en `auth/seguridad`, sigue el patrón de `EstadoOperadores`.
  - Se aplica cuando el token tiene `emp` y no tiene el claim de acceso de soporte.
  - Lee `(activo, version)` de `(usuario, empresa)` con una caché Caffeine de 10 s.
  - Si la membresía no está activa o la versión no coincide, falla con `invalid_token`, que Spring responde con 401. Un token sin `mv` cuenta como versión 0.
  - Se agrega a `ConfiguracionSeguridad.jwtDecoder` junto al de operadores.
- **Cuándo sube la versión:** `CuentasApi.desactivarMembresia`, `activarMembresia` y los métodos nuevos `subirVersion(usuarioId, empresaId)` y `subirVersiones(usuarios, empresaId)`. Todos usan `UPDATE ... SET version = version + 1` y vacían la caché tras el commit.
  - `desactivarMembresia` también revoca los tokens de renovación de `(usuario, empresa)`, con el método nuevo `TokenRenovacionRepositorio.revocarDeUsuarioEnEmpresa`.
- **Cambios en la base de la empresa:** `cambiarRoles` y `RolesServicio.actualizar`/`eliminar` cambian datos de la empresa. La versión sube **después del commit** de esa transacción, en un `afterCommit` que abre una transacción de control. Así:
  - si el cambio de la empresa falla, la versión no sube;
  - una renovación que llega entre los dos commits ya lee los permisos nuevos.
  - `RolesServicio` sube la versión de todos los usuarios con el rol editado. Si solo cambian el nombre o la descripción, no la sube.
- **Alternativa descartada: comprobar la membresía en `FiltroContextoEmpresa`.** Está en `plataforma` y no puede leer `auth`. Además, el validador cubre todas las rutas antes de que corra cualquier filtro de negocio.
- **Alternativa descartada: comparar `iat` con una fecha de cambio.** La precisión de segundos rechazaría el token recién renovado en el mismo segundo.

### 4. Límites del plan bajo bloqueo (22)
Un helper en `compartido`, `BloqueoTransaccional.tomar(EntityManager, clave)`, ejecuta `SELECT 1 FROM pg_advisory_xact_lock(hashtextextended(:clave, 0))` en la transacción en curso. El puerto pasa a `VerificadorLimites.verificar(recurso, LongSupplier contar)`:

- Los recursos de la base de la empresa (`SEDES`, `ALMACENES`, `PRODUCTOS`) toman el bloqueo `LIMITE:<recurso>` con el `EntityManager` de la empresa, dentro de la transacción del servicio que crea. Después cuentan y comparan. Cada empresa tiene su base, así que la clave no necesita el id de la empresa.
- `USUARIOS` se cuenta en la base de control. `CuentasApi.invitar` y `activarMembresia` reciben un `LongConsumer` que verifica el límite. Dentro de su `@TransaccionControl`, toman el bloqueo `LIMITE:USUARIOS:<empresaId>`, cuentan las membresías activas y pendientes, llaman al consumidor y recién entonces crean.
- `ModelosServicio`, la carga masiva de productos, toma el bloqueo una vez al principio.
- **Alternativa descartada: `SELECT ... FOR UPDATE` de la suscripción.** La suscripción está en la base de control y la mayoría de los recursos en la base de la empresa. Una transacción no puede bloquear en una base y escribir en otra.

### 5. RUC verificado (24)
- **Datos:** `plataforma.empresa.ruc_verificado BOOLEAN NOT NULL DEFAULT TRUE`, así las filas existentes quedan verificadas. Se reemplaza `ux_empresa_ruc_vigente` por un índice único sobre `ruc` con `WHERE estado <> 'ELIMINADA' AND ruc_verificado`.
- **Registro:** `registrarPublico` crea la empresa con `ruc_verificado = false`. `registrar` (plataforma) la crea verificada. Los dos rechazan con 409 cuando ya existe otra empresa no ELIMINADA con el RUC verificado, usando `existsByRucAndRucVerificadoTrueAndEstadoNot`.
- **Verificación:** `POST /api/v1/plataforma/empresas/{empresaId}/verificacion-ruc` (ADMIN, VENTAS) marca el RUC como verificado. Si el índice único lo rechaza, o la consulta previa encuentra otra verificada, responde 409 `RUC_VERIFICADO_EN_OTRA`. Queda una entrada en el historial de la empresa.
- **Repetidos:** `GET /api/v1/plataforma/ruc-repetidos` (ADMIN, VENTAS, SOPORTE) agrupa por RUC las empresas no ELIMINADA que lo comparten. Usa una ruta propia para no chocar con `/empresas/{empresaId}`.
- **Alternativa descartada: revisión previa sin aprovisionar.** El dueño legítimo esperaría a un humano antes de poder empezar la prueba.

### 6. Token del estado del registro (25)
- **Emisión:** `registrarPublico` genera un token aleatorio de 32 bytes en base64url y guarda su SHA-256 en `plataforma.empresa.hash_token_registro`. La respuesta del registro público (`RegistroAceptado`) suma `tokenEstado`. La plataforma no genera token.
- **Consulta:** `GET /api/v1/registro/{empresaId}/estado` lee la cabecera `X-Token-Registro` y compara la huella con `MessageDigest.isEqual`. Responde 404 `REGISTRO_NO_ENCONTRADO` en todos estos casos, sin distinguirlos:
  - la empresa no existe;
  - falta el token o no coincide;
  - la empresa está ELIMINADA;
  - `activadaEn` tiene más de 24 h.
- **Respuesta:** `PENDIENTE` → `EN_PROCESO`; `ERROR_APROVISIONAMIENTO` → `FALLIDA`, con el mensaje fijo "No pudimos preparar la empresa. El equipo de la plataforma ya fue avisado."; cualquier estado con `activadaEn` → `LISTA`.
- **CORS:** se agrega `X-Token-Registro` a las cabeceras permitidas, si la configuración las enumera.

### 7. Parámetros de sede (26)
- **Consulta:** `ParametrosServicio.consultar` llama a `sedes.resolver(sedeId)` cuando `sedeId` no es nulo. `resolver` responde 403 `SEDE_NO_PERMITIDA` sin acceso.
- **Historial:** si el usuario no tiene `accesoTotal`, `historial` filtra las filas con `sedeId` nulo o dentro de `sedes.accesibles()`.
- `valor`/`resolver`, que usa internamente el backend, no cambia, porque también lo llaman procesos sin usuario.

### 8. Límites públicos protegidos (35, 40)
La migración V1_25:
- marca `protegido = TRUE` en `TIENDA_WEB_CONSULTAS_MINUTO`, `TIENDA_WEB_PEDIDOS_HORA`, `TIENDA_WEB_SEGUIMIENTO_HORA`, `TIENDA_WEB_MAX_PEDIDOS_TELEFONO_DIA`, `TIENDA_WEB_MAX_PENDIENTES_TELEFONO` y `CAPTCHA_OBLIGATORIO`;
- inserta protegidos `TIENDA_WEB_CHATS_HORA` (5), `TIENDA_WEB_CHAT_MENSAJES_MINUTO` (30), `TIENDA_WEB_CHAT_CONVERSACION_MINUTO` (10) y `TIENDA_WEB_IMAGENES_MINUTO` (600), con `ON CONFLICT (codigo) DO UPDATE SET protegido = TRUE`.

Como `cargar` ya ignora los valores propios de un global protegido, los valores que alguna empresa guardó dejan de aplicarse sin tocar las bases de las empresas. `LimitadorPublico` sigue leyendo con `Parametros`.
- **Alternativa descartada: que `LimitadorPublico` lea el repositorio global directamente.** Dejaría el parámetro editable en la API de empresa, que lo aceptaría sin efecto.

### 9. Tienda web: seguimiento, imágenes y retorno del pago (27, 29, 30)
- **Seguimiento:** `LimitadorPublico.intentoSeguimiento(ip)` hace `tryConsumeAndReturnRemaining(1)` sobre la cubeta "S", y si no queda saldo responde 429. `devolverIntento(ip)` hace `addTokens(1)`, que no pasa de la capacidad. `PedidosPublicosServicio.verificado` descuenta antes de comparar y devuelve el intento si el código es correcto. Se eliminan `seguimientoPermitido` y `seguimientoFallido`.
- **Imágenes:** `LimitadorPublico.imagen(ip)` usa la cubeta "I" con `TIENDA_WEB_IMAGENES_MINUTO` por minuto. La llaman `foto`, `logo`, `banner` y la imagen de campaña, en lugar de `consulta`.
- **Consultas:** seguimiento, cancelación y retorno del pago llaman a `limitador.consulta(ip)` antes de todo.
- **Retorno del pago:** `PedidosPublicosServicio.retornoPago` guarda la última consulta a la pasarela por `cobroId` en una caché Caffeine de 30 s (`asMap().putIfAbsent`). Si ya hubo una consulta en la ventana, no llama a `pagos.actualizar` y responde el estado guardado. El proceso periódico y las notificaciones no pasan por esta espera.

### 10. Invalidación tras el commit (37)
Un helper en `compartido`, `TrasCommit.ejecutar(Runnable)`, registra un `afterCommit` si hay una transacción activa y si no, ejecuta en el acto. `SedesServicio.invalidar` lo usa, y su caché baja a 10 s. `EstadoMembresias` también lo usa. `EstadoOperadores` y `AccesosSoporte` quedan como están, para no tocar código ya probado.

### 11. Carpetas privadas (32)
Una clase de `compartido`, `CarpetaPrivada.preparar(Path raiz)`, se llama en los constructores de los dos almacenes:
- **Sin permisos POSIX:** si el sistema de archivos no tiene `PosixFileAttributeView`, crea la carpeta, registra un aviso y sale.
- **Carpeta nueva:** la crea con `PosixFilePermissions.asFileAttribute(rwx------)`. Las carpetas padre conservan los permisos por defecto.
- **Carpeta existente:**
  - lee sus atributos con `NOFOLLOW_LINKS`;
  - si es un enlace simbólico, lanza `IllegalStateException`;
  - si su dueño no es el usuario del servicio, lanza `IllegalStateException`. El usuario se obtiene con `lookupPrincipalByName(System.getProperty("user.name"))`;
  - si tiene permisos de grupo u otros, los quita con `setPosixFilePermissions` y registra un aviso.
- **Archivos y subcarpetas:** los almacenes crean las subcarpetas con 0700. Los archivos se abren con `Files.newByteChannel(p, CREATE_NEW o CREATE+TRUNCATE_EXISTING, WRITE, asFileAttribute(rw-------))`.

La decisión sobre una carpeta existente es una función pura, `problemas(esEnlace, esDelServicio, permisos)`, con pruebas unitarias. Las pruebas corren en Windows, donde la parte que toca el disco toma el camino sin POSIX.

### 12. Solicitudes mal formadas (33)
`ManejadorErrores.malformado` responde siempre "La solicitud no se pudo interpretar". Agrega la propiedad `campo` cuando se conoce:
- `MethodArgumentTypeMismatchException.getName`;
- `MissingServletRequestParameterException.getParameterName`;
- `MissingRequestHeaderException.getHeaderName`;
- `MissingServletRequestPartException.getRequestPartName`;
- en `HttpMessageNotReadableException`, la ruta de `JsonMappingException.getPath()` cuando la causa la trae.

`e.getMessage()` se registra en el log con nivel DEBUG.

## Risks / Trade-offs

- **[Riesgo]** Un cliente que esperaba 423 en el login ya no puede avisar del bloqueo. → El mensaje genérico basta. El registro público y el desbloqueo por tiempo no cambian. Va como **BREAKING** en el README.
- **[Riesgo]** Si el `afterCommit` que sube la versión falla después de cambiar roles en la base de la empresa, los tokens viejos valen hasta 15 minutos más. → Se registra como error en el log. La renovación ya lee los permisos nuevos, y el caso exige que falle la base de control justo después de otro commit.
- **[Riesgo]** El validador de membresía agrega una lectura de la base de control cada 10 s por usuario y empresa. → Mismo costo que el de operadores. La caché tiene tamaño acotado.
- **[Riesgo]** Con varios nodos, una membresía, una sede o un acceso de soporte desactivado sigue sirviendo hasta 10 s en los otros nodos. → Es el retraso documentado. Las specs lo aceptan para el caso de varias instancias.
- **[Compromiso]** Un RUC sin verificar permite que alguien opere una tienda con la razón social de otro negocio hasta que un operador revise. → La lista de RUC repetidos lo hace visible. El dueño legítimo ya no queda bloqueado.
- **[Riesgo]** Los clientes del registro deben guardar `tokenEstado`. Si lo pierden, no pueden consultar el estado. → La consulta es solo una ayuda: el administrador puede iniciar sesión en cuanto la empresa esté lista. Va como **BREAKING**.
- **[Riesgo]** Una instalación con la carpeta por defecto creada por otro usuario deja de arrancar. → Es la intención (falla cerrada). El error nombra la carpeta, y `RESPALDOS_DIRECTORIO`/`ARCHIVOS_DIR` permiten moverla.
- **[Riesgo]** Las comprobaciones POSIX no se ejercitan en las pruebas locales (Windows). → La decisión es una función pura con pruebas, y la parte que toca el disco es corta. Se verifica a mano en Linux antes de desplegar.
- **[Riesgo]** Proteger `CAPTCHA_OBLIGATORIO` puede romper pruebas que lo apagan por empresa. → Esas pruebas pasan a cambiar el global, como ya hace `PruebaIntegracion` con el tope de registros.

## Migration Plan

1. **V1_24 (auth, control):** `membresia.version` e `invitacion.nombre`.
2. **V1_25 (plataforma, control):**
   - `empresa.ruc_verificado` y `empresa.hash_token_registro`;
   - el cambio del índice único;
   - la protección y siembra de los parámetros públicos.
3. **Despliegue:** los tokens emitidos antes del despliegue no traen `mv` y valen como versión 0 hasta vencer. No hace falta cerrar sesiones.
4. **Clientes:**
   - el frontend del registro guarda `tokenEstado` y lo envía en `X-Token-Registro`;
   - el login deja de esperar 423.
5. **Rollback:**
   - las columnas nuevas se pueden ignorar;
   - el índice anterior no se puede volver a crear si ya hay RUC repetidos sin verificar, así que hay que resolverlos antes;
   - devolver `protegido = FALSE` a los parámetros es un `UPDATE`.
