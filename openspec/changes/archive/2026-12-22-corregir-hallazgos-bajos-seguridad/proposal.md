# Proposal

## Why

La auditoría de seguridad (corrida 1) dejó 23 hallazgos bajos. Los cambios `corregir-hallazgos-altos-seguridad` y `corregir-hallazgos-medios-seguridad` cerraron siete: el 28, el 31, el 34, el 36, el 38, el 39 y el 41. También cerraron la mitad del 20, porque invitar una cuenta existente ya no la une a la empresa sin aceptación.

Quedan dieciséis. Cada uno es menor por sí solo, pero en conjunto:

- dejan ver qué correos tienen cuenta;
- permiten ocupar el RUC de un negocio real;
- dejan que un usuario desactivado o con menos roles siga operando hasta 15 minutos;
- dejan que una empresa levante los límites públicos que protegen a todas las demás;
- exponen errores internos y archivos de otras empresas en un disco compartido.

Cerrarlos ahora termina la corrida 1 antes de construir la bitácora de auditoría y la observabilidad sobre este código.

## What Changes

- **Enumeración de cuentas (19, 20):**
  - El inicio de sesión de una cuenta bloqueada responde el mismo 401 "Credenciales inválidas" que una clave equivocada o un correo sin cuenta. El registro público mantiene su 423 `CUENTA_BLOQUEADA`, porque ahí un correo existente ya se distingue al pedir su clave.
  - Una invitación pendiente muestra el nombre que escribió quien invita y no el que la persona guardó en su cuenta. El nombre real aparece cuando la persona acepta.
  - **BREAKING:** el login deja de responder 423.
- **Membresía vigente en cada solicitud (21, 23):**
  - Cada membresía lleva una versión, que sube al desactivarla, reactivarla o cambiarle los roles, y al editar o eliminar un rol que el usuario tiene.
  - El token de empresa lleva esa versión. Cada solicitud comprueba que la membresía siga activa y con la misma versión. Si no, responde 401 y el cliente renueva el token, que vuelve a leer la membresía y los permisos actuales.
  - Desactivar una membresía revoca además sus tokens de renovación en esa empresa.
- **Límites del plan sin carreras (22):** contar y crear usuarios, sedes, almacenes y productos se hace en una sola transacción, con un bloqueo por empresa y recurso. Las solicitudes en paralelo ya no superan el plan.
- **RUC no verificado (24):**
  - Un RUC registrado desde el formulario público queda "no verificado" y no impide otro registro con el mismo RUC.
  - Un operador ADMIN o VENTAS marca un RUC como verificado. Desde ahí el RUC queda reservado para esa empresa.
  - La plataforma lista los RUC repetidos para revisarlos.
  - Las empresas que ya existen y las que registra un operador quedan verificadas.
- **Estado del registro (25):**
  - El registro devuelve un `tokenEstado`, y `GET /api/v1/registro/{empresaId}/estado` lo exige en la cabecera `X-Token-Registro`.
  - Responde solo `EN_PROCESO`, `LISTA` o `FALLIDA`, con un mensaje genérico en lugar del error interno.
  - Pasadas 24 horas desde que la empresa quedó activa, responde 404.
  - **BREAKING:** los clientes del registro deben guardar y enviar el token.
- **Parámetros de sede (26):** consultar un parámetro con `sedeId` exige acceso a esa sede. El historial de un parámetro muestra solo los cambios globales, los de empresa y los de las sedes del usuario.
- **Límites de la tienda web (27, 29, 30, 35, 40):**
  - Los límites públicos (`TIENDA_WEB_*`, incluidos los del chat) y `CAPTCHA_OBLIGATORIO` pasan a ser parámetros globales protegidos. Una empresa ya no puede cambiarlos. Los valores que alguna haya guardado dejan de aplicarse.
  - El seguimiento gasta un intento antes de comparar el código, y lo devuelve si el código es correcto.
  - El seguimiento, la cancelación y el retorno del pago cuentan en el límite de consultas. Las fotos, el logo y los banners cuentan en un límite propio de imágenes por minuto, más alto.
  - El retorno del pago consulta a la pasarela a lo sumo una vez cada 30 segundos por cobro.
- **Caché de sedes (37):** cambiar las sedes de un usuario o el estado de una sede vacía la caché después del commit, no antes. La caché dura 10 segundos en vez de 5 minutos, que es también el retraso máximo entre nodos.
- **Archivos en disco (32):**
  - Las carpetas de respaldos, exportaciones y archivos de las empresas se crean solo para el usuario del servicio (0700), y sus archivos con permiso 0600.
  - El arranque falla si una de esas carpetas es un enlace simbólico o pertenece a otro usuario. Si es del servicio pero la pueden leer otros, como la dejaba la versión anterior, se ajusta a 0700 con un aviso.
  - En sistemas de archivos sin permisos POSIX, como Windows en desarrollo, las comprobaciones se omiten con un aviso.
- **Solicitudes mal formadas (33):** el 400 `SOLICITUD_INVALIDA` responde un texto fijo, con el nombre del campo o del parámetro cuando se conoce. Ya no incluye el mensaje interno del parser.

## Capabilities

### New Capabilities
- `plataforma/almacenamiento-archivos`: dónde y con qué permisos guarda la plataforma en disco los respaldos, las exportaciones y los archivos de las empresas.

### Modified Capabilities
- `plataforma/autenticacion`:
  - el login bloqueado responde 401;
  - la invitación pendiente no revela el nombre de la cuenta;
  - la membresía se comprueba en cada solicitud.
- `plataforma/aprovisionamiento-empresas`:
  - el RUC se reserva solo cuando está verificado, y los operadores lo verifican;
  - la consulta del estado del registro exige un token y responde menos datos.
- `plataforma/planes-modulos`: los límites del plan se cumplen con solicitudes en paralelo.
- `plataforma/parametros`:
  - los límites públicos de la tienda web y el captcha quedan protegidos;
  - la consulta y el historial respetan las sedes del usuario.
- `plataforma/acceso-sedes`: los cambios de asignación y de estado de sede rigen apenas se confirman.
- `tienda/proteccion-tienda-web`:
  - el intento de seguimiento se cuenta antes de comparar;
  - el seguimiento, la cancelación, el retorno del pago y las imágenes entran a los límites por IP.
- `tienda/pagos-en-linea`: el retorno del cliente consulta a la pasarela con una espera mínima por cobro.
- `plataforma/rutas-api`: las solicitudes mal formadas responden un texto fijo.

## Impact

- **auth:**
  - `AutenticacionServicio.iniciarSesion` (401 con la cuenta bloqueada).
  - `CuentasApi`: el nombre de la invitación, la versión de la membresía y la revocación de los tokens de renovación al desactivar. `invitar` cuenta los usuarios del plan bajo un bloqueo.
  - `EmisorTokens`: claim con la versión de la membresía.
  - Validador nuevo `EstadoMembresias` en `ConfiguracionSeguridad.jwtDecoder`, con el patrón de `EstadoOperadores`.
  - `RolesServicio` (editar y eliminar roles suben la versión de los usuarios con ese rol) y `UsuariosEmpresaServicio`.
  - Migración de control V1_24: `membresia.version` e `invitacion.nombre`.
- **plataforma:**
  - `RegistroEmpresas` y `RegistroController`: RUC verificado y token de estado.
  - `PlataformaController`: verificar un RUC y listar los repetidos.
  - `ParametrosServicio` (consultar e historial).
  - `SedesServicio` (caché tras el commit y límite bajo bloqueo).
  - `LimitesPlan` y el puerto `VerificadorLimites`: cuentan dentro del bloqueo.
  - Migración de control V1_25: `empresa.ruc_verificado`, el índice único sobre los RUC verificados, la huella y el vencimiento del token de estado, y los parámetros públicos protegidos.
- **tienda:**
  - `AlmacenesServicio`, `ProductosServicio` y `ModelosServicio` (límites bajo bloqueo).
  - `LimitadorPublico` (seguimiento atómico, límite de imágenes) y `TiendaPublicaController`.
  - `PedidosPublicosServicio.retornoPago` (espera por cobro).
- **compartido:**
  - `ManejadorErrores.malformado`.
  - `AlmacenRespaldosDisco` y `AlmacenArchivosDisco`: permisos y comprobaciones al arrancar.
- **API:**
  - El login bloqueado ya no responde 423.
  - El registro devuelve `tokenEstado`, y su consulta exige `X-Token-Registro`.
  - Rutas nuevas de plataforma para verificar un RUC y listar los repetidos.
  - Los tokens anteriores a la versión de membresía siguen valiendo mientras la membresía no cambie.
- **Configuración:** el parámetro global nuevo `TIENDA_WEB_IMAGENES_MINUTO`, protegido. README actualizado.
- Sin dependencias Maven nuevas.
