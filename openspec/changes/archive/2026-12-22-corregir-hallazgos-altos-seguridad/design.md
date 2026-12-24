# Design

## Context

Ver proposal.md, sección Why. El estado actual que condiciona el diseño:

- **Cuentas y membresías.** Están en la base de control: `auth.usuario` y `auth.membresia` (con `activo`). Los roles y `rol_permiso` están en la base de cada empresa.
- **`CuentasApi.obtenerOCrear(correo, nombre, clave, exigirClave)`.** Es el único punto que crea cuentas desde la invitación (`exigirClave=false`) y desde el registro público (`exigirClave=true`). En el registro corre dentro de la transacción de `RegistroEmpresas.registrar`, que hace rollback ante cualquier `ErrorNegocio`.
- **Bloqueo por intentos.** Solo existe en `AutenticacionServicio.iniciarSesion`, con `Usuario.registrarFallo` en memoria y `noRollbackFor`. Ese método no es atómico: dos intentos en paralelo pierden incrementos.
- **`LimitadorSolicitudesIp`.** Solo filtra cuando `getRequestURI()` empieza con `/api/v1/auth/`, sobre la URI cruda.
- **Permisos de los roles.** `RolesApi.validarPermisos` solo comprueba la regex `MODULO:ACCION`.
  - `EmisorTokens.acceso` copia los permisos de la empresa al claim `permisos` junto a `plataforma=true` si la cuenta es operador.
  - `ConfiguracionSeguridad.convertidor` convierte cada permiso en autoridad.
  - El catálogo de permisos por módulo vive en la base de control (`Modulo.permisos`, módulo `plataforma`). `auth` no puede depender de `plataforma`.
- **Accesos de soporte.** Viven en la base de control.
  - `AccesosSoporte.estado` se guarda en caché 10 s, y la caché se invalida antes del commit.
  - `FiltroContextoEmpresa` solo mira si el acceso está abierto y si es de esa empresa.
  - `CuentasApi.desactivarOperador` y `cambiarRol` solo revocan tokens de renovación.
- **Correo.** `notificaciones` ya envía correo con `JavaMailSender` opcional y `app.notificaciones.correo.remitente`. `auth` no tiene correo propio.
- **`MiembroIncorporado`.** Lo escucha `SedesServicio.alIncorporarMiembro` (`@TransactionalEventListener(fallbackExecution = true)`), que ya fija el contexto de la empresa por su cuenta.

## Goals / Non-Goals

**Goals:**
- Cerrar los cuatro caminos de los hallazgos altos en el punto de decisión, y en dos capas donde la segunda es barata: validar al guardar y filtrar al emitir o al leer.
- No dejar ventanas por caché ni por orden de commit en lo que se toca: cierre de accesos, invalidación tras el commit y contador atómico.
- Mantener la separación de módulos de Spring Modulith: `auth` no conoce `plataforma` ni `notificaciones`, solo los puertos de `compartido/api`.

**Non-Goals:**
- Revalidar en cada solicitud si sigue vigente el operador de las rutas de plataforma (hallazgo 5, medio). Se hará en el cambio de auditoría y observabilidad.
- Verificar el correo en el registro público o en la creación de operadores. El correo queda sin verificar y la verificación llega con la primera invitación aceptada. La promoción a operador (hallazgo 13) queda fuera.
- La IP real detrás de un proxy (`X-Forwarded-For`, hallazgos 14, 17 y 18).
- Una pantalla de frontend para aceptar invitaciones. El backend solo arma el enlace con la URL configurada.

## Decisions

### 1. Invitación: membresía PENDIENTE y tabla `auth.invitacion`

- **Membresía.** `auth.membresia` gana `pendiente BOOLEAN NOT NULL DEFAULT FALSE`, siempre con `activo=false` mientras está pendiente. Así `seleccionarEmpresa`, `miembros` y `contarMembresiasActivas` no cambian. El límite de usuarios del plan cuenta las activas más las pendientes. Se descartó reemplazar `activo` por un `estado` enumerado porque obligaría a tocar todas las consultas de membresías sin ganar seguridad.
- **Tabla `auth.invitacion`.** Columnas: `id`, `usuario_id`, `empresa_id`, `hash_token` (SHA-256 hex, único), `expira_en`, `usada_en`, `anulada_en`, `creada_por` y `creada_en`.
- **Token.** Son 32 bytes de `SecureRandom` en Base64URL. Solo se guarda su hash. Una búsqueda por hash no filtra tiempos útiles, porque el valor es aleatorio.
- **`CuentasApi.invitar(correo, nombre, empresaId, invitadoPor)`.** Reemplaza el uso de `obtenerOCrear(..., false)`:
  1. Busca o crea la cuenta. Una cuenta nueva recibe el hash de una clave aleatoria que nadie conoce, `correo_verificado=false`, y nunca la clave del que invita.
  2. Crea o actualiza la membresía en `PENDIENTE`. Si ya está activa responde 409. Si estaba inactiva y no pendiente, no se reactiva por esta vía: responde 409 y pide usar el cambio de estado.
  3. Anula las invitaciones vigentes de ese par y crea una nueva.
  4. Devuelve el token en claro solo al llamador interno, que lo envía por correo.
- **Aceptación.** `CuentasApi.aceptarInvitacion(token, claveNueva)` está en `@TransaccionControl` y bloquea la fila de la invitación con `PESSIMISTIC_WRITE`:
  1. Si no existe, o está usada, anulada o vencida, responde 410 `INVITACION_NO_VIGENTE` con la misma respuesta en todos los casos.
  2. Si `!correo_verificado`, exige `claveNueva` (≥ 8) y entonces:
     - fija la clave;
     - pone `correo_verificado=true`;
     - reinicia el bloqueo;
     - revoca todos los tokens de renovación de la cuenta (`tokens.revocarDeUsuario`).
  3. Activa la membresía y marca la invitación como usada.
  4. Publica `MiembroIncorporado`. El oyente de sedes ya fija el contexto de la empresa y corre después del commit, así que funciona igual desde una ruta pública.
- **Alternativa descartada: código mostrado al administrador.** Quien invita conocería el código, así que no prueba quién es dueño del correo. El usuario eligió el envío por correo.
- **Alternativa descartada: pedir solo login y aceptar.** No protege la cuenta creada de antemano por el atacante, porque el atacante también puede iniciar sesión.

### 2. Correo y catálogo por puertos en `compartido/api`

- **`CorreoPlataforma`.** Expone `boolean configurado()` y `void enviar(String para, String asunto, String texto, String html)`. Lo implementa `notificaciones` reutilizando `JavaMailSender` y el remitente de `CanalCorreo`. `UsuariosEmpresaServicio` lo consume con `ObjectProvider`.
  - Si falta o no está configurado, responde 422 `CORREO_NO_CONFIGURADO` antes de crear nada.
  - El envío ocurre después del commit (`TransactionSynchronization.afterCommit`). Si falla, queda registrado en el log y la invitación sigue `PENDIENTE`; el administrador puede reenviarla.
  - Se envía después del commit porque enviar dentro de la transacción dejaría correos con enlaces a invitaciones revertidas.
- **`CatalogoPermisos`.** Expone `Set<String> todos()`. Lo implementa `plataforma` (`CatalogoPlataforma`) leyendo los permisos de todos los módulos del catálogo en cada guardado de rol, sin caché: guardar un rol es poco frecuente y así no hay invalidación que olvidar. `RolesServicio.crear/actualizar` lo consume con `ObjectProvider`; sin implementación (pruebas unitarias de `auth`) solo aplica la regla del espacio reservado.
  - Se valida contra todo el catálogo y no solo contra los módulos contratados, porque al descontratar un módulo los roles con sus permisos no deben volverse inválidos.

### 3. Espacio reservado `PLATAFORMA` en tres capas

- **Al guardar.** `RolesApi.validarPermisos` rechaza todo permiso cuyo módulo sea `PLATAFORMA` y toda cadena que empiece con `PLATAFORMA`. `CatalogoPlataforma.crearModulo` rechaza el código `PLATAFORMA`.
- **Al emitir.** `EmisorTokens.acceso` y `EmisorTokens.soporte` filtran los permisos que empiezan con `PLATAFORMA` antes de firmar.
- **Al leer.** `ConfiguracionSeguridad.convertidor` ignora en el claim `permisos` cualquier valor que empiece con `PLATAFORMA`. Las autoridades `PLATAFORMA` y `PLATAFORMA:<rol>` salen solo de los claims `plataforma` y `rolOperador`.
- **Migración `V1_53` de empresa.** `DELETE FROM rol_permiso WHERE permiso LIKE 'PLATAFORMA%'`.
- **Alternativa descartada: arreglar solo el convertidor.** Bastaría, pero dejaría datos basura en los roles y una regla implícita. Las tres capas cuestan unas pocas líneas.

### 4. Registro público: comprobación previa con bloqueo atómico

- **Comprobación de la clave.** `RegistroEmpresas.registrar` deja de ser una sola transacción. Primero llama a `CuentasApi.comprobarClaveDeRegistro(correo, clave)`, en su propia transacción de control con `noRollbackFor = ErrorNegocio`, y recién después registra en otra transacción. Si el correo no tiene cuenta, la comprobación no hace nada. Usa un `RegistroIntentos` de `auth`, que también usa `iniciarSesion`:
  1. Si `bloqueado(ahora)`, responde 423 `CUENTA_BLOQUEADA`, igual que el login.
  2. Si la clave es incorrecta, o la cuenta está inactiva, llama a `registrarFallo` y responde 409, el mismo conflicto de hoy.
  3. Si es correcta, llama a `registrarExito`.
- **Contador atómico.** `registrarFallo` es un `UPDATE auth.usuario SET intentos_fallidos = CASE …, bloqueado_hasta = CASE … WHERE id = ?` en una sola sentencia. Corre en la transacción de quien llama, que no se revierte ante `ErrorNegocio`, así que el fallo queda guardado aunque se responda con error. En READ COMMITTED, PostgreSQL serializa las actualizaciones de la misma fila y reevalúa la expresión, así que no se pierden incrementos. `iniciarSesion` usa el mismo método, lo que corrige también los hallazgos 16 y 31.
- **Alternativa descartada: transacción nueva (`REQUIRES_NEW`) para el contador.** Se probó y cada intento fallido pedía una segunda conexión mientras retenía la primera. Con 10 intentos en paralelo se agotaba el pool y las solicitudes quedaban esperando: un ataque de denegación de servicio.
- **Alternativa descartada: bloqueo optimista con `@Version`.** Bajo carrera convertiría intentos en errores 500 o reintentos, y el `UPDATE` atómico es más simple.

### 5. Limitador por IP sobre la ruta normalizada

- `shouldNotFilter` decide con `UrlPathHelper` (`getPathWithinApplication`, decodificada y sin `;` ni segmentos `..`), la misma forma con la que resuelve el enrutador de Spring.
- Filtra:
  - `/api/v1/auth/**`, que incluye la aceptación de invitaciones nueva;
  - `POST /api/v1/registro`.
- La consulta `GET /api/v1/registro/{id}` queda fuera para no gastar el cupo de quien consulta el estado de su registro.
- **Alternativa descartada: rechazar las URI con `%`.** Rompería rutas legítimas con caracteres codificados en parámetros de ruta.

### 6. Fin de los accesos de soporte por evento de dominio

- **Evento `OperadorRevocado(operadorId, motivo)`.** Lo publica `CuentasApi` en `desactivarOperador`, con motivo `OPERADOR_DESACTIVADO`, y en `cambiarRol` cuando el rol cambia, con motivo `OPERADOR_CAMBIO_DE_ROL`.
- **Oyente en `plataforma.soporte`.** Es un `@EventListener` síncrono dentro de la misma transacción de control. Cierra todos los accesos abiertos del operador:
  - `a.cerrar(motivo)`, con la columna nueva `plataforma.acceso_soporte.motivo_cierre` (migración de control `V1_22`, en el módulo `plataforma`);
  - el historial `SOPORTE` de cada empresa con `accion=CIERRE` y el motivo;
  - la invalidación de la caché en `afterCommit`.
- Es síncrono y no `@TransactionalEventListener(AFTER_COMMIT)` para que la desactivación y el cierre sean atómicos: si el cierre falla, la desactivación también se revierte.
- **Segunda capa.** `AccesosSoporte.Estado` gana `operadorVigente`, calculado al cargar la caché con `CuentasApi.buscarOperador(id)`: activo, operador y con rol `ADMIN` o `SOPORTE`. `FiltroContextoEmpresa` exige `abierto() && operadorVigente()`.
- **Invalidación tras el commit.** `cerrar` y `revocar` pasan a invalidar la caché en `afterCommit`, lo que corrige también el hallazgo 38 (bajo), porque es la misma utilidad.
- **Alternativa descartada: que `BackofficeController` llame a ambos servicios.** Otro camino que desactive operadores, como un script o un endpoint futuro, se saltaría el cierre.

## Risks / Trade-offs

- **[BREAKING] El frontend y los clientes que usaban `claveTemporal` dejan de poder crear usuarios con clave.** → El campo se ignora en vez de dar error 400, y la respuesta muestra `estado=PENDIENTE`. Se documenta en el README.
- **Plataformas sin SMTP no pueden invitar.** → Es una decisión explícita del usuario. El error 422 es claro, y el README indica cómo configurar `spring.mail.*`.
- **La migración deja todas las cuentas sin verificar.** Un usuario legítimo que acepte una invitación a otra empresa tendrá que poner una clave nueva y perderá sus sesiones abiertas. → Es aceptable: ocurre una vez por cuenta, y es lo que protege a las cuentas ya creadas con una clave ajena.
- **Cuentas que ya se unieron a otra empresa por el camino vulnerable.** → No se pueden distinguir. Se documenta como riesgo residual, y se puede revisar con las membresías creadas por invitación a cuentas de otra empresa.
- **Si el correo falla después del commit, la invitación queda PENDIENTE sin aviso al administrador.** → Se registra en el log y existe el reenvío. El cambio de observabilidad puede exponer estos fallos.
- **`operadorVigente` vive en la caché de 10 s.** → El cierre síncrono ya cubre el camino normal. La caché solo afecta a cambios hechos por fuera de `CuentasApi`, como una edición directa de la base.
- **El rechazo de permisos fuera del catálogo puede romper pruebas que crean roles con permisos inventados.** → La tarea de pruebas las ajusta a permisos reales del catálogo.

## Migration Plan

1. **Control `V1_21__seguridad_cuentas.sql`:**
   - `auth.usuario.correo_verificado BOOLEAN NOT NULL DEFAULT FALSE`;
   - `auth.membresia.pendiente BOOLEAN NOT NULL DEFAULT FALSE`;
   - `auth.invitacion` con sus índices (hash único; `usuario_id, empresa_id`).
2. **Control `V1_22__cierre_soporte.sql`** (módulo `plataforma`): `plataforma.acceso_soporte.motivo_cierre VARCHAR(40)`.
3. **Empresa `V1_53__permisos_reservados.sql`:** borra los permisos `PLATAFORMA%` de `rol_permiso`. Se aplica a cada empresa con el migrador existente al arrancar.
4. **Pruebas de migración.** `EsquemaAnterior.ULTIMA` pasa a `"1.53"`, y `SIN_MULTI_SEDE` también borra la fila de `V1_53` del historial de Flyway (la migración solo borra datos) para las pruebas que migran desde esquemas anteriores.
5. **Vuelta atrás.** Las columnas nuevas tienen valores por defecto, así que la versión anterior arranca sobre el esquema nuevo. Con esa versión, una membresía pendiente se ve como inactiva, que es lo seguro. La versión anterior no lee `auth.invitacion`.
