# Gestión de tiendas multirubro: backend

Servicio REST (Spring Boot 3.5, Java 21) para gestionar tiendas de pymes peruanas como SaaS. Tiene una base de control y crea automáticamente una base de datos PostgreSQL por empresa.

## Estructura

| Módulo Maven | Contenido |
|---|---|
| `compartido` | Errores RFC 7807, contexto de empresa, seguridad común, contratos entre módulos |
| `auth` | Login, JWT RS256, renovación rotativa, bloqueo por intentos, roles y usuarios por empresa |
| `plataforma` | Registro y aprovisionamiento de empresas, planes y módulos, parámetros y listas, sedes, multi-tenancy |
| `tienda/catalogo` | Productos, categorías, códigos de barras, presentaciones |
| `tienda/almacenes` | Almacenes y ubicaciones jerárquicas |
| `tienda/inventario` | Ingresos, salidas, transferencias, ajustes, kárdex, ingreso masivo/CSV |
| `tienda/ventas` | Reporte diario, venta detallada, clientes, anulación, resumen y cuentas por cobrar |
| `tienda/personal` | Puestos, empleados, turnos, horarios y adelantos |
| `tienda/caja` | Cajas, sesiones, movimientos, cierre y fondo de guardado |
| `tienda/finanzas` | Cuentas de dinero (banco, billeteras, POS), liquidación de tarjeta y préstamos |
| `tienda/notificaciones` | Perfil y calendario tributario, bandeja de avisos de vencimientos y resumen diario por correo y WhatsApp |
| `tienda/precios` | Historial y cambios de precio, margen objetivo y precio sugerido, promociones y cupones |
| `tienda/simuladores` | Rentabilidad por producto y categoría, simuladores de promociones y de precios, escenarios y comparación con lo real |
| `tienda/reportes` | Reportes personalizados sobre fuentes de datos de los demás módulos: diseño, ejecución, gráfico y descarga en Excel, CSV y PDF |
| `tienda/tiendaweb` | Tienda web pública por empresa, carrito, pedidos por WhatsApp y web con reservas, seguimiento, gestión y protección antiabuso |
| `tienda/pagos` | Pagos en línea: cuentas de pasarela con credenciales cifradas, pasarela simulada, cobros, notificaciones, consultas, reembolsos y conciliación |
| `tienda/mesaayuda` | Mesa de ayuda: canales de WhatsApp y chat web, bandeja de conversaciones, contactos, tickets con plazos y métricas de atención |
| `app` | Aplicación ejecutable (`gestion.jar`) y pruebas de integración |

Cada módulo expone su API en el paquete raíz. Los subpaquetes (`datos`, `servicio`, `web`, `control`) son internos. `ArquitecturaModulosTest` (Spring Modulith) hace cumplir esa regla.

## Requisitos

- JDK 21 o superior y Maven 3.9+
- PostgreSQL 15+ con un usuario que pueda crear bases (`CREATEDB`). Opcional: Docker para usar `docker-compose.yml`.

## Arranque local

1. Levantar PostgreSQL (o usar uno propio):

   ```powershell
   $env:BD_CLAVE = "<clave-local>"
   $env:BD_PUERTO = "5433"   # opcional, si el 5432 ya está ocupado
   docker compose up -d
   ```

   Con el contenedor, use `BD_USUARIO=gestion` y, si cambió el puerto, `BD_URL_PLANTILLA=jdbc:postgresql://localhost:5433/{bd}`.

2. Configurar las variables de entorno:

   | Variable | Por defecto | Uso |
   |---|---|---|
   | `BD_URL_PLANTILLA` | `jdbc:postgresql://localhost:5432/{bd}` | `{bd}` se reemplaza por la base de control o la de cada empresa |
   | `BD_USUARIO` / `BD_CLAVE` | `postgres` / vacío | Credenciales de PostgreSQL |
   | `BD_CONTROL` | `plataforma_control` | Nombre de la base de control |
   | `BD_ESPERA_BLOQUEO` | `10s` | Tiempo máximo que una operación de una empresa espera a otra; `0s` lo quita (ver [Tiempo máximo de espera](#tiempo-máximo-de-espera)) |
   | `OPERADOR_CORREO` / `OPERADOR_CLAVE` | vacío | Operador de la plataforma que se crea al arrancar. Con una clave de más de 72 bytes, la aplicación no arranca |
   | `JWT_CLAVE_PRIVADA` / `JWT_CLAVE_PUBLICA` | vacío | Claves RSA en PEM. Vacías: se generan al arrancar (solo desarrollo; los tokens no sobreviven reinicios) |
   | `PUERTO` | `8080` | Puerto HTTP |
   | `PUERTO_GESTION` / `GESTION_DIRECCION` | `8081` / `127.0.0.1` | Puerto de sondas y métricas, y su dirección (ver [Observabilidad](#observabilidad)) |
   | `LOG_FORMATO` | vacío | Formato de los logs: texto, o `ecs`, `logstash` o `gelf` para JSON |
   | `INVITACIONES_URL_ACEPTACION` | vacío | Página del frontend que recibe el enlace de invitación (se le añade `?token=...`). Escríbala terminada en `#`, por ejemplo `https://app.ejemplo.pe/invitacion#`, por la misma razón que la siguiente. Vacía, o sin correo saliente (`spring.mail.*` y `app.notificaciones.correo.remitente`), invitar usuarios responde 422 `CORREO_NO_CONFIGURADO` |
   | `CONTRASENA_URL_ENLACE` | vacío | Página del frontend que recibe el enlace para crear la contraseña (se le añade `?token=...`). Escríbala terminada en `#`, por ejemplo `https://app.ejemplo.pe/contrasena#`: lo que va después de `#` no llega al servidor web, y así el token no queda en sus registros. Vacía, o sin correo saliente, el primer acceso solo se puede entregar en pantalla (ver [Primer acceso](#primer-acceso)) |
   | `PROXIES_CONFIABLES` | vacío | Redes de los proxies o balanceadores delante de la aplicación, separadas por comas (`10.0.0.0/8,2001:db8::/48`). **Obligatoria detrás de un proxy** |
   | `TURNSTILE_SITE_KEY` / `TURNSTILE_SECRET` | vacío | Captcha de Cloudflare Turnstile para el registro público, la tienda web y el chat web |
   | `FACTURACION_CLAVE_CIFRADO` | vacío | Clave AES-256 en Base64 (32 bytes) de las credenciales del proveedor de facturación electrónica. Vacía: no se pueden conectar cuentas ni emitir (ver [Facturación electrónica](#facturación-electrónica-módulo-facturacion)); respaldarla como secreto |

   **Dirección del cliente.** Los límites por IP (inicio de sesión, registro, tienda web) cuentan la dirección de quien se conecta. `X-Forwarded-For` solo se lee si la conexión llega desde una red de `PROXIES_CONFIABLES`, y entonces se toma la última dirección de la cabecera que no es de un proxy confiable. Sin la variable, la cabecera se ignora y se avisa una vez en el registro: detrás de un proxy, todos los clientes compartirían la dirección del proxy y un solo cliente llenaría el límite de todos. Una red más amplia que /8 en IPv4 o /32 en IPv6, o mal escrita, impide arrancar. Las direcciones IPv6 cuentan por su prefijo /64, para que rotar direcciones dentro de una misma red no multiplique el límite.

3. Compilar y ejecutar:

   ```powershell
   mvn -q -DskipTests install
   java -jar app/target/gestion.jar
   ```

4. Abrir la documentación en `http://localhost:8080/swagger-ui.html`.

## Convención de rutas de la API

Las rutas siguen, adaptadas al español, las guías de [Zalando](https://opensource.zalando.com/restful-api-guidelines/), [Google (AIP-122 y AIP-136)](https://google.aip.dev/122) y [Microsoft Azure](https://github.com/microsoft/api-guidelines/blob/vNext/azure/Guidelines.md). Todo endpoint las cumple; el cambio OpenSpec `convencion-de-rutas` renombró las rutas anteriores, que ahora responden 404.

1. **Recursos en plural, minúsculas y con guiones:** `/cuentas-por-cobrar`, `/reportes-diarios`.
2. **Nombres que se entienden solos.** Si el sustantivo es ambiguo, se completa: `/modelos-producto`, `/atributos-variante`.
3. **Cada identificador va detrás de su colección.** En rutas anidadas, el parámetro lleva el nombre del recurso: `/modelos-producto/{modeloId}/variantes/{varianteId}`. Como máximo tres niveles de colección.
4. **Sin verbos en la ruta.** El método dice la acción: `GET` consulta, `POST` crea, `PUT` reemplaza, `PATCH` cambia una parte y `DELETE` borra.
5. **Activar, desactivar, pausar o reanudar es cambiar el estado:** `PATCH /{recurso}/{id}/estado`.
6. **Una operación del negocio con sus propios datos o efectos es un sustantivo en singular bajo el recurso:** `POST /ventas/{ventaId}/anulacion`, `/cierre`, `/confirmacion`, `/variantes/generacion`. Los cálculos que no guardan nada siguen la misma regla: `/simulacion`, `/vista-previa`.
7. **Una consulta calculada dice qué devuelve:** `/matriz-stock`, `/estado-cuenta`, `/antiguedad`.
8. **Los filtros van en la consulta, no en la ruta:** `?activo=true`, `?leido=false`. Los parámetros van en camelCase, como los campos del JSON (`categoriaId`, `modeloId`). Aquí la convención se aparta de Zalando, que pide snake_case, y sigue a Azure.
9. **Quitar un dato opcional es un `DELETE` sobre su sub-recurso,** no un `null` en el cuerpo: `DELETE …/precio-propio`.
10. **Se mantiene el prefijo `/api/v1`.** Las guías lo desaconsejan, pero cambiarlo rompería a todos los clientes sin ganar claridad.
11. **Las rutas sin sesión van bajo `/api/v1/publico`:** `/publico/tiendas/{slug}/productos`.

Un cuerpo que no se puede leer (JSON roto, un valor fuera de una lista cerrada, un tipo equivocado) o un parámetro de tipo equivocado (`?sedeId=abc`) responden 400 `SOLICITUD_INVALIDA` con un texto fijo y, cuando se conoce, la propiedad `campo` (`sedeId`, `items[0].cantidad`). El detalle técnico del analizador queda solo en el registro, en nivel DEBUG.

Todo número decimal de un cuerpo JSON, de un parámetro de la URL, de un parámetro `DECIMAL`, del CSV de ingreso masivo o de un filtro de reporte admite hasta 30 dígitos significativos, una escala entre −30 y 30, un texto de hasta 100 caracteres y un valor absoluto menor que 10 000 000 000, el mayor que cabe en todas las columnas de dinero y cantidad. Fuera de ese límite (por ejemplo `1E+999999999` o `1E+20`), responde 400 `VALIDACION` en el campo (`lineas[0].precio`), sin calcular con el número. El límite está en `compartido/numeros` y se aplica al `ObjectMapper` de la aplicación; un `new ObjectMapper()` creado a mano no lo tiene.

Algunos campos tienen un máximo menor en su servicio: posición y medidas de almacenes y ubicaciones, giro, comisión de tarjeta, horas extra, porcentajes de promociones, márgenes y lotes de precios (hasta 1000), y la tasa de un préstamo (hasta 1000). Si aun así un valor calculado no cabe en su columna, por ejemplo el total de una compra con cantidad y costo enormes, la API responde 400 `VALIDACION` sin campo, no 409: `DialectoJpa` traduce el desborde de PostgreSQL (SQLState `22003`) a `NumeroNoCabeEnColumna` antes de que un servicio lo confunda con un registro duplicado.

## Primer uso

1. `POST /api/v1/registro` con RUC (11 dígitos, empieza en 10 o 20), razón social, rubro, administrador y `captchaToken`. Responde 202 con `{empresaId, estado: "EN_PROCESO", registradoEn, tokenEstado}`.
   - **Cambio incompatible:** el estado del registro se consulta con `GET /api/v1/registro/{empresaId}/estado` y la cabecera `X-Token-Registro: <tokenEstado>`. Responde `EN_PROCESO`, `LISTA` o `FALLIDA` (con el mensaje fijo "No pudimos preparar la empresa. El equipo de la plataforma ya fue avisado."; el error técnico solo lo ve el operador en la ficha). Sin token, con otro token, con una empresa registrada por la plataforma o pasadas 24 horas desde que la empresa quedó activa, responde 404 `REGISTRO_NO_ENCONTRADO`, igual que para una empresa inexistente. En la base solo queda la huella SHA-256 del token.
   - El RUC de un registro público queda **sin verificar**: no impide otro registro con el mismo RUC. Solo un RUC verificado (el de una empresa que registró un operador, el de las empresas anteriores a este cambio o uno verificado en el backoffice) responde 409 a un registro nuevo, público o de la plataforma.
   - **Cambio incompatible:** el formulario de registro debe mostrar el captcha y enviar `captchaToken`. `GET /api/v1/registro/configuracion` (pública) devuelve `{captchaClavePublica}`, vacía si el captcha no está configurado.
   - Sin captcha o con uno inválido, 400 `CAPTCHA_INVALIDO`; si Turnstile no responde, 503 `CAPTCHA_NO_DISPONIBLE`. Sin `TURNSTILE_*`, 503 `CAPTCHA_NO_CONFIGURADO`, salvo con el parámetro global `CAPTCHA_OBLIGATORIO` en falso (solo desarrollo). El captcha se verifica antes que todo lo demás: sin él no se comprueba ninguna clave ni se crea nada.
   - Tope global: el parámetro protegido `REGISTROS_PUBLICOS_POR_DIA` (50 por defecto) limita las empresas registradas por esta ruta en las últimas 24 horas. Al llegar al tope responde 429 `DEMASIADOS_REGISTROS` con `Retry-After`. Las empresas que registra un operador en `/api/v1/plataforma/empresas` no cuentan ni se limitan.
   - Tope por fuente, antes del global: el parámetro protegido `REGISTROS_PUBLICOS_POR_FUENTE_DIA` (3 por defecto, de 1 a 50) limita los registros públicos de las últimas 24 horas desde una misma IP (una IPv6 cuenta por su red /64, y la IP es la que queda después de los proxies confiables) y para un mismo correo de administrador, sin distinguir mayúsculas. Al alcanzarlo responde el mismo 429 `DEMASIADOS_REGISTROS` con `Retry-After`, sin decir cuál tope fue. La empresa guarda solo la huella SHA-256 de la IP y del correo, y las huellas de más de 24 horas se borran en el siguiente registro público. Varias tiendas detrás de una misma IP pueden necesitar que un operador las registre desde la plataforma.
2. El aprovisionador (cada 5 s) crea la base `emp_<id sin guiones>`, la migra, siembra parámetros y listas del rubro, sincroniza los módulos del plan de prueba (30 días) y crea el rol Administrador. Se consulta con `GET /api/v1/registro/{id}/estado` y el `tokenEstado`.
3. `POST /api/v1/auth/sesiones {correo, clave}` inicia la sesión y `PUT /api/v1/auth/sesiones/actual/empresa {empresaId}` devuelve el token de la empresa, que se envía como `Authorization: Bearer ...`. La sesión se renueva con `POST /auth/sesiones/renovacion`, se cierra con `POST /auth/sesiones/cierre` y se consulta con `GET /auth/sesiones/actual`.
   - **Cambio incompatible:** el token de renovación ya no viene en la respuesta ni se acepta en el cuerpo. Viaja en la cookie `serviapp_renovacion` (`HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/api/v1/auth/sesiones`), que dura lo mismo que el token. Renovar y cerrar no llevan cuerpo. Sin cookie, renovar responde 401. Cerrar la sesión o un 401 al renovar borran la cookie.
   - Elegir empresa pide las dos cosas: el token de acceso y la cookie de la misma persona. La cookie se gasta como al renovar y la sesión sigue siendo la misma, así que cerrarla cierra todo. El token de acceso solo no alcanza para abrir otra sesión. Entrar de nuevo cierra la sesión de la cookie que se reemplaza.
   - Lo que se hace con la cuenta de una misma persona va en orden: entrar, elegir empresa, renovar, cambiar la contraseña o el rol y quitar el acceso esperan su turno, que es la fila de su cuenta (`SesionesPersona`). Así ninguna sesión anterior sobrevive a un cambio de contraseña, aunque se estuviera renovando. Una operación nueva toma primero la cuenta y después la familia de tokens, y cierra las sesiones de una persona solo con `SesionesPersona`. Tras cambiar la contraseña, un token de acceso ya entregado sigue sirviendo hasta que vence, 15 minutos como máximo; al quitar el acceso o cambiar el rol deja de servir en la siguiente solicitud.
   - Renovar y cerrar responden 403 `ORIGEN_NO_PERMITIDO` si el navegador indica (`Sec-Fetch-Site`) que lo pide otra página, aunque sea de un subdominio.
   - Cada token de renovación sirve una sola vez, también si llega dos veces a la vez: la segunda recibe 401 `TOKEN_REUTILIZADO` y se cierran las sesiones derivadas. Cerrar la sesión mientras se renueva deja sin efecto también el token nuevo.
   - `SESION_COOKIE_SEGURA=false` permite la cookie por HTTP. Solo para desarrollo.

El operador gestiona módulos, planes, contrataciones, suspensiones, reintentos, migraciones y parámetros globales en `/api/v1/plataforma/**`. El backoffice completo (empresas, cobros, implementación y soporte) se describe en [Backoffice de la plataforma](#backoffice-de-la-plataforma).

## Primer acceso

El equipo de la plataforma no fija la contraseña de nadie. Cuando registra una empresa o crea un operador con un correo sin cuenta, la persona recibe un acceso que solo sirve para crear la suya y vence a las 72 horas (`app.auth.contrasena.vigencia`). **Cambio incompatible:** `POST /api/v1/plataforma/empresas` y `POST /api/v1/plataforma/operadores` ya no usan una clave; si llega, se ignora.

| `entrega` | Qué recibe la persona | Qué ve el equipo (`accesoNuevo`) |
|---|---|---|
| `CORREO` (por defecto) | Un enlace de un solo uso | `{entrega, vence, correoEnviado}` |
| `PANTALLA` | La clave temporal que le dicte el equipo | `{entrega, vence, claveTemporal}`, solo en esa respuesta |

- `POST /api/v1/auth/contrasena {token, clave}` (pública) crea la contraseña desde el enlace. Verifica el correo, cierra las sesiones y responde 204, sin abrir una sesión. Un enlace vencido, usado, reemplazado o desconocido responde 410 `ENLACE_NO_VIGENTE`.
- `POST /api/v1/auth/clave-inicial {correo, claveTemporal, clave}` (pública) cambia la clave temporal por la contraseña y devuelve la misma sesión que `POST /auth/sesiones`. Con cualquier otra clave responde el 401 genérico y cuenta el fallo en el mismo bloqueo.
- Con una clave temporal, `POST /auth/sesiones` no entrega tokens: 403 `CLAVE_POR_CAMBIAR`, o 403 `CLAVE_TEMPORAL_VENCIDA`. En el registro público responde 409 `CLAVE_POR_CAMBIAR`.
- `POST /api/v1/plataforma/empresas/{empresaId}/administrador/acceso {entrega}` y `POST /api/v1/plataforma/operadores/{operadorId}/acceso {entrega}` (solo ADMIN) generan otro acceso y anulan el anterior. Si la persona ya creó su contraseña, 409 `CLAVE_YA_CREADA`; un operador desactivado, 409 `OPERADOR_INACTIVO`; una empresa dada de baja o eliminada, 409.
- Sin correo saliente o sin `CONTRASENA_URL_ENLACE`, la entrega `CORREO` responde 422 `CORREO_NO_CONFIGURADO` y no crea nada. Si el envío falla, la cuenta queda creada con `correoEnviado: false` y un ADMIN genera otro acceso.
- Si el correo del administrador ya tiene cuenta, no recibe otro acceso y `accesoNuevo` no viene. Una cuenta del registro público sin verificar responde 409 `CORREO_NO_VERIFICADO`, y una desactivada, 409 `CUENTA_INACTIVA`.
- La ficha de la empresa trae `accesoAdministrador` y la lista de operadores, `acceso`: `{estado, entrega, vence}` con `PENDIENTE`, `VENCIDO` o `CREADO`. El historial registra `ACCESO` con la forma de entrega y quién la hizo.
- Una contraseña tiene de 8 caracteres a 72 bytes. Fuera de eso, 400 en `clave`, también en el registro y en las invitaciones.

## Recuperar la contraseña

Quien olvidó su contraseña pide un enlace, que llega al correo de su cuenta, vence en 1 hora (`app.auth.recuperacion.vigencia`) y sirve una sola vez. Lo recibe la misma página que el primer acceso (`CONTRASENA_URL_ENLACE`) y se usa con `POST /api/v1/auth/contrasena`.

- `POST /api/v1/auth/recuperacion {correo}` (pública, dentro del límite por IP) responde el mismo 202 exista o no la cuenta. Buscarla y enviar el correo ocurre después de responder. Pedir el enlace no cambia la contraseña, no cierra sesiones y no anula un primer acceso pendiente.
- `POST /api/v1/plataforma/empresas/{empresaId}/administrador/recuperacion {motivo}` y `POST /api/v1/plataforma/operadores/{operadorId}/recuperacion {motivo}` (solo ADMIN) lo envían al administrador inicial de una empresa o a un operador activo. Responden 202 `{correo, vence, correoEnviado}`, nunca el enlace. El historial de cada empresa que administra esa cuenta registra `RECUPERACION` con el motivo; en la base de control, `auth.enlace_contrasena` guarda quién lo pidió y por qué, también para los operadores.
- **Máximo:** 3 enlaces por cuenta en una hora (`app.auth.recuperacion.maximo-por-hora`), sin importar quién los pida. En la ruta pública, el siguiente responde igual y no envía nada; a un operador le responde 429 `DEMASIADOS_ENVIOS`. Cuentan los que salieron: si el envío falla, ese enlace se descarta y el anterior sigue sirviendo. Cada enlace enviado anula el de recuperación anterior.
- **Al usarlo** se guarda la contraseña nueva, se quita el bloqueo por intentos, se cierran todas las sesiones y los accesos de soporte del operador, el correo queda verificado, se anulan los demás enlaces de la cuenta y sale un aviso por correo. Si el aviso falla, el cambio se mantiene. Un token de acceso ya entregado sirve hasta que vence, 15 minutos como máximo; en ese rato, el de un operador todavía podría abrir otro acceso de soporte. Ante una sesión robada, conviene desactivar al operador y reactivarlo después de que cambie su contraseña.
- **Otros errores:** 409 `ACCESO_PENDIENTE` si la persona aún no creó su contraseña (le corresponde otro [primer acceso](#primer-acceso)), 409 `CUENTA_INACTIVA` u `OPERADOR_INACTIVO`, 409 si la empresa está dada de baja o eliminada, y 422 `CORREO_NO_CONFIGURADO` sin correo saliente.

## Usuarios de la empresa e invitaciones

Quien invita nunca fija la clave de nadie. **Cambio incompatible:** `POST /api/v1/usuarios` ya no usa `claveTemporal`; si llega, se ignora.

- `POST /api/v1/usuarios {correo, nombre, roles}` (`CONFIGURACION:USUARIOS`) crea la membresía `PENDIENTE` y envía al correo un enlace de un solo uso que vence a las 72 horas (`app.auth.invitaciones.vigencia`). Un correo sin cuenta recibe una cuenta sin clave utilizable. El límite de usuarios del plan cuenta las activas más las pendientes, también al reactivar a un usuario. Este y los límites de sedes, almacenes y productos se comprueban con un bloqueo dentro de la transacción que crea, así que varias solicitudes simultáneas no superan el límite. Sin correo saliente configurado responde 422 `CORREO_NO_CONFIGURADO` y no crea nada.
- `GET /api/v1/usuarios` muestra `estado`: `ACTIVO`, `INACTIVO` o `PENDIENTE`. Mientras la invitación está pendiente, el nombre es el que escribió quien invitó (también en el reenvío y en el correo), nunca el que la persona guardó en una cuenta que ya existía; al aceptar se ve el nombre de la cuenta. Activar con `PATCH .../estado` a un usuario pendiente responde 409 `INVITACION_NO_ACEPTADA`, y desactivarlo responde 409 `INVITACION_PENDIENTE`: para que no entre, se cancela su invitación.
- `POST /api/v1/usuarios/{usuarioId}/invitacion` reenvía con un enlace nuevo; el anterior deja de servir. `DELETE /api/v1/usuarios/{usuarioId}/invitacion` cancela la invitación y quita al usuario de la empresa.
- `POST /api/v1/auth/invitaciones/consulta {token}` (pública, dentro del límite por IP) muestra la invitación antes de aceptarla: `empresa`, `nombre` (el que escribió quien invitó), `correo`, `roles`, `vence` y `requiereClave`. No la gasta ni la cambia, y responde el mismo 410 `INVITACION_NO_VIGENTE` que la aceptación. Si no se pueden leer los roles, `roles` va vacío.
- `POST /api/v1/auth/invitaciones/aceptacion {token, clave}` (pública, dentro del límite por IP) activa la membresía y deja al usuario en la sede principal. Si el correo de la cuenta nunca se verificó (cuentas nuevas, las creadas en el registro público y todas las anteriores a este cambio), exige `clave` (400 sin ella), reemplaza la anterior, cierra todas las sesiones y marca el correo como verificado. La respuesta dice en `claveCreada` si guardó esa clave: con el correo ya verificado se ignora. Un token vencido, usado, reemplazado, cancelado o desconocido responde 410 `INVITACION_NO_VIGENTE`.

**Fuerza bruta.** Registrar una empresa con el correo de una cuenta existente exige su clave y cuenta los fallos en el mismo bloqueo que el inicio de sesión: tras 5 fallos (`app.auth.max-intentos`), la cuenta queda bloqueada durante `app.auth.bloqueo`. El registro responde 423 `CUENTA_BLOQUEADA`. **Cambio incompatible:** el inicio de sesión de una cuenta bloqueada ya no responde 423 sino el mismo 401 `Credenciales inválidas` que un correo sin cuenta, aun con la clave correcta, para no revelar qué correos existen. El límite por IP (`app.auth.solicitudes-por-minuto-ip`, 429 `DEMASIADAS_SOLICITUDES`) cubre `/api/v1/auth/**` y `POST /api/v1/registro`, y decide sobre la ruta decodificada, así que una ruta con `%xx` no lo evita.

**Administradores y roles.** Una persona administradora tiene el rol de sistema Administrador y una membresía activa.

- **Siempre queda una:** cambiar roles, desactivar a la persona o cesar a su empleado responde 409 `ULTIMO_ADMINISTRADOR` si es la última. Las invitaciones pendientes y las personas desactivadas no cuentan.
- **Solo un Administrador toca ese rol:** darlo, quitarlo, invitar con él, cancelar, reemplazar o reenviar esa invitación, y desactivar o reactivar a quien lo tiene responde 403 `SOLO_ADMINISTRADOR` a cualquier otra persona, aunque tenga `CONFIGURACION:USUARIOS`. Lo mismo al dar un rol que incluye `CONFIGURACION:ROLES`, invitar con él, o reactivar o reenviar la invitación a quien lo tiene. El cese sigue la misma regla (ver "Cese y acceso al sistema" en Asistencia y planilla).
- **Cesar cancela la invitación:** si la persona vinculada al empleado aún no la aceptó y quien cesa puede quitarle el acceso, su enlace deja de servir y pierde sus roles.
- `DELETE /api/v1/roles/{id}` (`CONFIGURACION:ROLES`) borra un rol que nadie tiene. Si alguien lo tiene, aunque esté pendiente o desactivado, responde 409 `ROL_EN_USO` con el número de `personas`. El rol de sistema no se borra.
- `GET /api/v1/roles` acepta también `CONFIGURACION:USUARIOS`, para poder elegir un rol al invitar.
- **Cambio incompatible:** `roles` vacío responde 400 al invitar y al cambiar roles. Cada persona tiene al menos uno.
- **Advertencia:** quien tiene `CONFIGURACION:ROLES` puede ampliar los permisos de su propio rol y de cualquier otro, menos el de Administrador. Conviene darlo solo a personas de confianza.

**Sesiones al cambiar la membresía.** El token de acceso de una empresa lleva la versión de la membresía (claim `mv`). La versión sube al desactivar o reactivar al usuario (`PATCH /api/v1/usuarios/{usuarioId}/estado`), al cambiar sus roles (`PUT /api/v1/usuarios/{usuarioId}/roles`) y al editar los permisos de un rol que tiene (`PUT /api/v1/roles/{id}`; cambiar solo el nombre no la sube). Desde la siguiente solicitud, el token anterior responde 401 aunque no haya vencido; el cliente renueva la sesión y recibe los permisos actuales. Desactivar a un usuario revoca además sus tokens de renovación de esa empresa; sus sesiones en otras empresas siguen. El estado se lee con una caché de 10 segundos que se vacía al confirmar cada cambio. Un token emitido antes de este cambio (sin `mv`) cuenta como versión 0 y sirve hasta vencer mientras la membresía no cambie.

**Orden de los roles** (cambio `inicio-por-rol-y-persona`, #31). Se guarda el orden en que se dieron los roles a cada persona (`usuario_rol.orden`): el primero es su rol principal, que decide su inicio.

- Al cambiar los roles, los que conserva mantienen su orden y los nuevos van al final, en el orden enviado. Enviar los mismos roles en otro orden no cambia el principal. Al quitar el principal, lo es el siguiente.
- `roles` se recibe como lista con orden al invitar y al cambiar roles. `GET /api/v1/usuarios` muestra los roles en ese orden, con el principal primero. Antes no garantizaba ninguno.
- Los permisos siguen siendo la suma de todos los roles.
- **Advertencia al actualizar:** el orden real de quienes ya tenían varios roles no se guardó. La migración `V1_81` pone primero el Administrador y después los demás, del rol más antiguo de la empresa al más nuevo. Si a alguien no le sirve, puede personalizar su inicio, o quien administra le quita los roles y se los vuelve a dar.

**Permisos reservados.** Un rol de empresa solo admite permisos del catálogo de módulos y nunca `PLATAFORMA*` (400). Las autoridades de la plataforma salen solo de la cuenta del operador.

## Inicio de cada rol y de cada persona

El inicio tiene tres capas: el original del sistema, el de cada rol y el de cada persona (cambio `inicio-por-rol-y-persona`, #31). Un inicio son hasta seis accesos rápidos y al menos una tarjeta, en orden, cada tarjeta con su ancho en doce columnas.

- `GET /api/v1/inicio` (cualquier sesión con empresa) da el inicio propio: el que guardó la persona, si no el de su rol principal y, si tampoco hay, el original. `origen` dice de cuál salió (`PERSONA`, `ROL` u `ORIGINAL`) y `rolId` es el rol principal.
- `PUT /api/v1/inicio {accesos, tarjetas: [{codigo, ancho}]}` lo personaliza y `DELETE /api/v1/inicio` vuelve al del rol. No se audita: es una preferencia.
- `GET /api/v1/inicio/catalogo` lista las tarjetas (con ancho inicial y mínimo) y los accesos que la persona puede poner.
- `GET`, `PUT` y `DELETE /api/v1/roles/{rolId}/inicio` (`CONFIGURACION:ROLES`) ven, guardan y devuelven al original el inicio de un rol, también el del Administrador. La respuesta trae el `catalogo` de ese rol. Se audita como `ROLES.INICIO_CAMBIADO` y `ROLES.INICIO_ORIGINAL`. Gana el último que guarda. Borrar el rol borra su inicio.
- Cambiar el inicio de un rol no toca el de quien ya personalizó el suyo.

**Catálogo.** Cada tarjeta y cada acceso pide un módulo activo y uno de sus permisos, y un permiso solo cuenta si su módulo está activo (`pe.gestion.plataforma.inicio.CatalogoInicio`). Lo que no se puede usar no se muestra, pero tampoco se borra: si el módulo o el permiso vuelve, reaparece en su lugar. El catálogo no da datos: cada tarjeta usa las rutas de su módulo, con sus permisos.

**Originales.** El del Administrador tiene el resumen, las tareas, la agenda, las sedes y lo que espera visto bueno, con nueva venta, recibir pedido y registrar gasto. El de los demás roles tiene el resumen, las tareas y la agenda, con los tres primeros accesos del catálogo que permitan sus permisos. El sistema no adivina el inicio por el nombre del rol: los inicios de cajero, almacenero y los demás del prototipo son ejemplos de lo que la empresa puede armar.

**Validación.** Un acceso de más, un código repetido, inexistente o que la persona no puede usar, una lista sin tarjetas o un ancho fuera del mínimo de la tarjeta y 12 responden 400 en `accesos` o `tarjetas`, y no se guarda nada. El inicio de un rol se valida con los permisos del rol, no con los de quien lo edita.

**Soporte.** Un acceso de soporte ve el original según sus permisos y no guarda ni borra ningún inicio (403 `SOPORTE_SIN_INICIO`).

Migraciones de empresa `V1_81` (orden de los roles) y `V1_82` (tablas `inicio_rol` e `inicio_usuario`).

## Tareas de hoy y agenda de la semana

Las tareas y la agenda del inicio se calculan al consultar, de los datos de los otros módulos (cambio `tareas-y-agenda-del-inicio`, #31). No se guarda ninguna lista aparte y nadie marca una tarea a mano. Basta una sesión con empresa: funcionan en todos los planes, sin el módulo `NOTIFICACIONES`. Sin empresa seleccionada responden 403.

- `GET /api/v1/inicio/tareas?sedeId=` da `{fecha, total, hechas, tareas, siguiente, incompletas}`. Cada tarea junta lo de un tipo en una sede: `{codigo, sedeId, sede, pendientes, hechas, estado}`, con estado `PENDIENTE` o `HECHA`. Una tarea sin nada pendiente ni hecho hoy no aparece. `siguiente` es la primera pendiente; cerrar la caja va al final y es la siguiente solo si no queda otra.
- `GET /api/v1/inicio/agenda?fecha=&sedeId=` da la semana, de lunes a domingo, que contiene `fecha` (por defecto, hoy en Lima): `{desde, hasta, dias: [{fecha, total, eventos}], incompletas}`. Cada día entrega hasta 50 eventos y su `total`. Un evento es `{tipo, sedeId, sede, referenciaId, titulo, detalle, monto, vencido}`.
- Con `sedeId`, solo esa sede; sin acceso, 403 `SEDE_NO_PERMITIDA`. Sin él, las sedes de la persona. Lo que no tiene sede se muestra solo a quien ve todas, salvo los mensajes de la mesa de ayuda, que siguen solo su permiso.
- Si un módulo falla al calcular lo suyo, se entrega lo de los demás y su módulo va en `incompletas`. El log registra solo el módulo y el tipo de error, sin datos de clientes.

**Tareas.** Una tarea aparece a quien tiene el permiso para hacerla y su módulo activo, no según el nombre de su rol. Con varios roles, las de todos, sin repetir. `hechas` cuenta lo terminado hoy cuando el módulo guarda cuándo se hizo; si no lo guarda, la tarea desaparece al terminarla.

| Código | Permiso | Pendiente | Hecha hoy |
|---|---|---|---|
| `ABRIR_CAJA` | `CAJA:OPERAR` | Sede con cajas activas y ninguna abierta hoy | Sede con una caja abierta hoy |
| `REPONER_PRODUCTOS` | `INVENTARIO:INGRESAR` o `COMPRAS:ANOTAR` | Productos bajo su mínimo en la sede | — |
| `RECIBIR_TRASLADOS` | `INVENTARIO:RECIBIR` | Traslados en tránsito hacia la sede | Recibidos hoy |
| `ATENDER_SOLICITUDES` | `INVENTARIO:TRASLADAR` | Solicitudes pendientes en la sede de origen | Atendidas o rechazadas hoy |
| `ENVIAR_LISTA_COMPRA` | `COMPRAS:ANOTAR` | Lista abierta con productos | Listas enviadas hoy |
| `RECIBIR_COMPRAS` | `COMPRAS:RECIBIR` | En el terminal, o en camino y esperadas hoy o antes | Llegadas a la tienda hoy |
| `CONTAR_RECIBIDO` | `COMPRAS:RECIBIR` | Recibidas sin terminar de contar | Conteos terminados hoy |
| `APROBAR_RECIBIDO` | `COMPRAS:APROBAR` | Por aprobar | Aprobadas hoy |
| `PAGAR_PROVEEDORES` | `COMPRAS:PAGAR` | Deudas que vencen hoy o ya vencieron | — |
| `COBRAR_CLIENTES` | `VENTAS:COBRAR` | Créditos que vencen hoy o ya vencieron | — |
| `PAGAR_OBLIGACIONES` | `FINANZAS:OPERAR` | Gastos fijos, alquileres que paga la empresa y cuotas de préstamos recibidos, que vencen hoy o ya vencieron | — |
| `MARCAR_ASISTENCIA` | `PERSONAL:ASISTENCIA` | Con turno ya empezado y sin marca hoy | Marcados hoy |
| `ARMAR_TURNOS` | `PERSONAL:HORARIOS` | Desde el jueves, quienes tienen turnos esta semana y ninguno la próxima | — |
| `ATENDER_PEDIDOS_WEB` | `TIENDA_WEB:PEDIDOS` | Los que avisa la bandeja | — |
| `RESPONDER_MENSAJES` | `MESA_AYUDA:ATENDER` | Conversaciones abiertas, suyas o sin asignar, cuyo último mensaje es del cliente | — |
| `RESOLVER_COMPROBANTES` | `FACTURACION:EMITIR` | Los que avisa la bandeja | — |
| `CERRAR_CAJA` | `CAJA:OPERAR` | Su caja abierta; con `CAJA:SUPERVISAR`, todas | Las cerradas hoy |

Las tareas de caja no traen montos. Cada fuente cuenta en la base sin traer filas, salvo las que reutilizan las consultas de la bandeja: finanzas, pedidos web, comprobantes y la reposición, que se calcula sede por sede. El número de consultas no crece con la cantidad de datos.

**Agenda.** Trae los vencimientos de gastos fijos, alquileres, préstamos, cuentas por pagar y por cobrar, tributos, suscripción, baja de la empresa y fechas especiales, con los mismos permisos que en la bandeja. Lo vencido sin resolver aparece en el día de hoy con `vencido: true`, y no aparece al consultar otra semana. Además:

- `RECEPCION`: recepciones en camino o en el terminal, el día de su `llegadaEsperada` (`COMPRAS:VER`, `RECIBIR`, `GESTIONAR` o `APROBAR`);
- `TURNO`: con `PERSONAL:VER`, los turnos de sus sedes agrupados por sede, día y turno, con el número de personas; sin él, solo los del empleado vinculado a su usuario, y sin empleado vinculado, ninguno;
- `COMPROBANTE`: comprobantes sin aceptar y ventas por emitir en el último día de su plazo de envío (`FACTURACION:EMITIR`), aunque la bandeja todavía no avise de ellos.

Los pedidos web, los tickets de atención y los cobros en línea no entran: se atienden en el momento y no se planean.

## Backoffice de la plataforma

API de los operadores de la plataforma en `/api/v1/plataforma/**`. El portal gráfico no es parte de este backend.

**Operadores y roles.** Cada operador tiene un rol, que va en el token (`rolOperador`) y da la autoridad `PLATAFORMA:<ROL>`. La cuenta de `OPERADOR_CORREO` se crea o se promueve como `ADMIN` al arrancar.

| Rol | Puede |
|---|---|
| `ADMIN` | Todo: planes y módulos, operadores, parámetros globales, cronograma tributario, canales de notificación, migraciones, anulación de pagos, notas ajenas |
| `VENTAS` | Ver empresas, registrarlas, asignar plan, registrar pagos, ver lo cobrado, extender pruebas, suspender y reactivar, notas, implementación y su responsable, marca de la empresa |
| `SOPORTE` | Ver empresas e historial, notas, implementación, accesos de soporte, reintentar aprovisionamientos, inconsistencias de módulos, recálculo de saldos, ver respaldos y restauraciones, pedir respaldos manuales |

Los operadores se gestionan en `/operadores` (solo ADMIN): `GET`, `POST {correo, nombre, rol, entrega}`, `POST /{operadorId}/acceso {entrega}` (ver [Primer acceso](#primer-acceso)), `PUT /{id}/rol` y `PATCH /{operadorId}/estado {activo}`. Desactivar o cambiar el rol revoca sus sesiones. Siempre debe quedar un ADMIN activo (409 `ULTIMO_ADMINISTRADOR`).

- Una cuenta que ya es usuaria de una empresa puede ser también operador solo si su correo está verificado: conserva su clave y se cierran todas sus sesiones. Con el correo sin verificar responde 409 `CORREO_NO_VERIFICADO`; la persona debe verificarlo antes (aceptando una invitación, por ejemplo).
- Si la cuenta de `OPERADOR_CORREO` ya existía sin verificar, al arrancar se le pone `OPERADOR_CLAVE` y se cierran sus sesiones.
- Cada solicitud con un token de operador comprueba que la cuenta siga activa, siga siendo operador y tenga el mismo rol; si no, responde 401. El estado se guarda 10 segundos por nodo y se limpia al cambiarlo en ese nodo: con varios nodos, un operador desactivado o degradado pierde su autoridad en todos en 10 segundos como máximo.

**Empresas.**

- `GET /empresas?texto&estado&plan&venceHasta&enGracia&implementacion&pagina&tamano`: listado paginado (20 por defecto, hasta 100). El texto busca en RUC, razón social y correo sin distinguir mayúsculas ni tildes. Cada fila trae estado, plan, ciclo, fin del período, si está en gracia y el avance de la implementación.
- `GET /ruc-repetidos` (ADMIN, VENTAS y SOPORTE): RUC que comparten dos o más empresas no eliminadas, con cada empresa, su estado, su fecha de registro y si su RUC está verificado.
- `POST /empresas/{empresaId}/verificacion-ruc` (ADMIN y VENTAS) marca el RUC como verificado tras comprobar al titular, y deja `RUC_VERIFICADO` en el historial. Si otra empresa ya tiene ese RUC verificado, responde 409 `RUC_VERIFICADO_EN_OTRA`. Desde entonces, ningún registro nuevo puede usar ese RUC.
- `GET /empresas/{empresaId}`: ficha con los datos de siempre más `suscripcion`, `modulos`, `uso` (usuarios, almacenes, productos y sedes frente a sus límites; `disponible: false` si la base de la empresa no responde), los últimos 5 `pagos`, `implementacion`, `ultimaNota`, `ultimoRespaldo` (el último completado) y `baja` (la última baja, con su plazo y su error si lo hubo).
- `POST /empresas/{empresaId}/suspension {motivo}` y `POST /empresas/{empresaId}/reactivacion {motivo}`. Al reactivar, la empresa queda `VENCIDA` si su período y su gracia ya terminaron.
- `POST /empresas/{empresaId}/extension-prueba {dias, motivo}`: de 1 a 30 días, hasta 60 en total. Una prueba vencida se reabre desde hoy. Una empresa con plan pagado responde 409 `NO_ESTA_EN_PRUEBA`.
- `GET|POST /empresas/{empresaId}/notas` y `DELETE /empresas/{empresaId}/notas/{notaId}` (solo el autor o un ADMIN).
- `GET /empresas/{empresaId}/historial?tipo&pagina&tamano`: registro, activación, estados, planes, pagos (`PAGO` incluye los anulados), extensiones, módulos, notas, implementación, soporte, marca, accesos entregados al administrador y enlaces de recuperación, con el operador (nulo en los procesos nocturnos).

**Marca de la empresa.** El nombre comercial y el logo con que la empresa ve la aplicación. Solo se muestran con un plan pagado; con el plan de prueba se ve la marca de ServiApp Plus.

- `GET /empresas/{empresaId}/marca` y `GET /empresas/{empresaId}/marca/logo` (cualquier operador): lo guardado, se muestre o no.
- `PUT /empresas/{empresaId}/marca {nombreComercial}` (ADMIN y VENTAS): de 1 a 60 caracteres; nulo lo quita.
- `PUT /empresas/{empresaId}/marca/logo` (multipart `archivo`: JPEG, PNG o WebP de hasta 1 MB y de 64 a 2000 px por lado; no SVG) y `DELETE /empresas/{empresaId}/marca/logo` (ADMIN y VENTAS).
- Con un plan de prueba, cambiar el nombre o subir un logo responde 409 `PLAN_SIN_MARCA`; quitar el logo se permite siempre. Volver a la prueba no borra la marca: reaparece al pagar.
- Si la base de la empresa no se puede usar, 409 `EMPRESA_EN_MANTENIMIENTO` o `EMPRESA_NO_DISPONIBLE`.
- **Lado de la empresa.** `GET /api/v1/marca` (cualquier usuario, aunque la empresa esté vencida) devuelve `{nombre, propia, logo, mostrarPie}`: el nombre comercial o, si falta, la razón social; `logo` es la huella de la imagen o nulo, y `mostrarPie` es verdadero solo en la prueba. `GET /api/v1/marca/logo` devuelve la imagen, o 404 si no hay o el plan es de prueba. El navegador confirma la huella en cada uso, porque la dirección es la misma para todas las empresas de un usuario.
- **Al elegir empresa.** `GET /api/v1/mis-empresas/{empresaId}/marca` devuelve `{nombre, logo}` de una empresa en la que la persona está activa, haya elegido una o no, y `GET /api/v1/mis-empresas/{empresaId}/marca/logo`, su imagen. En la prueba, `nombre` es la razón social y no hay logo. Una empresa ajena, inexistente o con la invitación sin aceptar responde el mismo 404, también a operadores y accesos de soporte. Si su base no está disponible, 409. No cuentan para el límite por IP de las rutas de autenticación.
- La marca se guarda en la base de la empresa (`marca_empresa`), así que entra en sus respaldos, su exportación y su baja. Una restauración devuelve la marca que había en el respaldo. No se usa en comprobantes ni correos, y el logo de la tienda web es otro.

**Suscripciones y pagos.** Cada empresa tiene períodos de suscripción. Cada período copia las condiciones del plan (módulos y límites) y su precio cuando se crea, así que editar un plan no cambia lo que la empresa tiene hasta su siguiente período. El período vigente es el último que ya empezó; el fin es el último día cubierto, contando los períodos pagados por adelantado.

- `POST /empresas/{empresaId}/pagos {fecha, monto, medio, referencia, observacion, plan, ciclo, periodos}`. `medio`: `TRANSFERENCIA`, `YAPE`, `PLIN`, `EFECTIVO`, `TARJETA` u `OTRO`. `ciclo`: `MENSUAL` (por defecto) o `ANUAL` (usa `precioAnual` del plan). `periodos`: de 1 a 12. El pago empieza en su fecha si la empresa está en prueba o vencida, y si no, el día siguiente al fin actual. Si el monto no es el esperado (precio × períodos), la observación es obligatoria. Un pago con otro plan cambia el plan cuando empieza su período.
- `GET /empresas/{empresaId}/pagos` y `POST /empresas/{empresaId}/pagos/{pagoId}/anulacion {motivo}` (ADMIN; solo el último pago vigente).
- `GET /pagos?desde&hasta&medio&plan`: pagos del rango y total cobrado (sin los anulados).
- `POST /empresas/{empresaId}/plan {plan}`: cambia el plan de inmediato sin cobrar, hasta el fin actual. Una empresa vencida responde 409 `REQUIERE_PAGO`.
- **Gracia.** Un plan pagado sigue operando `DIAS_GRACIA` días (parámetro global, 7 por defecto, de 0 a 30) después de su fin; la prueba no tiene gracia. El proceso de las 00:10 aplica los períodos que empiezan y pasa a `VENCIDA` (solo lectura) lo que salió de plazo. `POST /vencimientos` lo ejecuta a pedido.
- **Lado de la empresa.** `GET /api/v1/suscripcion` (cualquier usuario, aunque la empresa esté vencida) devuelve plan, ciclo, precio, fin, días restantes, gracia y los últimos pagos. La bandeja de notificaciones muestra el aviso "Renovación del plan …" (fuente `SUSCRIPCION`, permiso `CONFIGURACION:MODULOS`, 7 días antes por defecto) hasta que se registra el pago que renueva.

**Planes.** `PUT /planes/{codigo} {nombre, precio, precioAnual, modulos, limites}`, `PATCH /planes/{codigo}/estado {activo}` (ADMIN). Un plan desactivado no se puede registrar, asignar ni cobrar, salvo la renovación de quien ya lo tiene. Siempre debe quedar un plan de prueba activo (409 `PLAN_PRUEBA_REQUERIDO`). Los límites admiten `USUARIOS`, `ALMACENES`, `PRODUCTOS` y `SEDES` (semillas de sedes: PRUEBA 3, BASICO 2, PRO 5).

**Implementación.** Checklist por empresa con `SEDE`, `ALMACEN`, `PRODUCTOS` (10), `USUARIOS` (2), `CAJA`, `PRIMERA_VENTA` y `CAPACITACION` (manual). Los pasos automáticos se calculan con los datos de la empresa; un paso cuyo módulo no está contratado no aplica.

- `GET /empresas/{empresaId}/implementacion`.
- `POST /empresas/{empresaId}/implementacion/{paso} {estado, nota}`: `COMPLETO` (solo `CAPACITACION`), `OMITIDO` con motivo o `PENDIENTE` para deshacer.
- `PUT /empresas/{empresaId}/implementacion/responsable {operadorId}`.

La implementación queda `COMPLETA` la primera vez que todo lo aplicable está completo u omitido, y no vuelve atrás.

**Acceso de soporte.** Un operador SOPORTE o ADMIN abre un acceso temporal y auditado a una empresa:

- `POST /empresas/{empresaId}/soporte {motivo, minutos, modo}`: de 15 a 240 minutos; `modo` `LECTURA` (por defecto) o `COMPLETO`. Devuelve `{acceso, token, expiraEn}`. El token es de la empresa, sin renovación y sin acceso a `/plataforma`. `COMPLETO` solo se permite si la empresa activó el parámetro `SOPORTE_ESCRITURA` (`PUT /api/v1/parametros/SOPORTE_ESCRITURA`).
- En modo lectura, cualquier escritura responde 403 `ACCESO_SOPORTE_LECTURA`. Un acceso vencido, cerrado o revocado responde 401 `ACCESO_SOPORTE_TERMINADO`. Las reglas de empresa vencida o suspendida se aplican igual.
- Cada solicitud queda registrada con método, ruta, código HTTP y hora, y los cambios quedan firmados por el usuario del operador.
- Ningún acceso de soporte, ni `COMPLETO`, recibe `CONFIGURACION:USUARIOS`, `CONFIGURACION:ROLES` ni `CONFIGURACION:EXPORTAR_DATOS`: no puede invitar ni cambiar usuarios, crear o cambiar roles, exportar los datos de la empresa, ni tampoco listar sus usuarios (403). Esas tareas las hace la empresa.
- Operador: `GET /empresas/{empresaId}/soporte`, `GET /soporte/{accesoId}` y `POST /soporte/{accesoId}/cierre`.
- Empresa (`CONFIGURACION:USUARIOS`): `GET /api/v1/soporte/accesos`, `GET /api/v1/soporte/accesos/{id}` y `POST /api/v1/soporte/accesos/{id}/revocacion`.

## Sedes y acceso por sede

Cada usuario opera en las sedes que tiene asignadas, y una de ellas es su sede por defecto. Las asignaciones viven en la base de la empresa (`usuario_sede`) y se guardan en memoria 10 segundos y se olvidan al confirmar cada cambio de asignación; no viajan en el token.

- `GET /api/v1/sedes` lista las sedes activas del usuario, con `porDefecto` marcada. `?todas=true` (`CONFIGURACION:SEDES`) lista todas, también las inactivas.
- `POST /api/v1/sedes {codigo, nombre, direccion, telefono}` (`CONFIGURACION:SEDES`) crea una sede, dentro del límite `SEDES` del plan.
- `GET|PUT /api/v1/usuarios/{usuarioId}/sedes {sedeIds, sedePorDefectoId}` (`CONFIGURACION:USUARIOS`) consulta y cambia las sedes de un miembro. La sede por defecto debe estar entre las asignadas y todas deben estar activas (400); un usuario que no es miembro da 404.
- Al aceptar su invitación, un usuario queda en la sede principal. Al migrar, los usuarios existentes quedaron en todas las sedes activas con la principal por defecto.
- El permiso `CONFIGURACION:TODAS_LAS_SEDES`, que el Administrador tiene por defecto, y los accesos de soporte operan en todas las sedes sin asignarlas. Los procesos programados y la tienda pública no tienen usuario y no se limitan por sede.

**Cambio de comportamiento.** Sin `sedeId`, una operación usa la sede por defecto del usuario, ya no siempre la principal. Una sede no asignada da 403 `SEDE_NO_PERMITIDA` y registrar datos en una sede inactiva da 409 `SEDE_INACTIVA`. Abrir una sesión en la caja de una sede ajena o cerrada también se rechaza. Una venta, la entrega de un pedido web y una devolución usan un almacén de su sede: con el almacén de otra sede responden 400 en `almacenId` (mover stock entre sedes es un traslado).

**Consultas por sede.** Con `sedeId`, la consulta muestra esa sede (403 si el usuario no la tiene); sin él, muestra las sedes del usuario, y todas si tiene acceso total. Lo de toda la empresa (cuentas de dinero o gastos fijos sin sede) siempre se muestra. Siguen esta regla:
- `GET /ventas/resumen`, `GET /ventas/reportes-diarios` (nuevo `sedeId`) y `GET /ventas/consumos-personal`;
- `GET /cuentas-por-cobrar/documentos` y `/antiguedad` (nuevo `sedeId`);
- `GET /cajas`, `GET /cajas/sesiones`, `GET /compras`, `GET /compras/recepciones`, `GET /personal/empleados`, `GET /planillas/periodos` y `GET /pedidos-web`;
- `GET /gastos-fijos`, `/vencimientos` y `/resumen`, `GET /alquileres` y `/vencimientos`, `GET /cuentas-dinero` y `/posicion` (nuevo `sedeId` donde no lo había);
- `GET /simuladores/rentabilidad` y `GET /inventario/bajo-minimo` (nuevo `sedeId`: cuenta solo los almacenes activos de la sede);
- `GET /almacenes` y `GET /inventario/productos/{productoId}/stock` (nuevo `sedeId`).

**Almacenes e inventario de otra sede.** Un registro puntual de una sede sin acceso responde igual que si no existiera:
- el detalle de un almacén, sus ubicaciones y el detalle de una ubicación dan 404, como el plano;
- el kárdex con el `almacenId` de otra sede da 404. Un almacén inexistente también da 404, ya no una lista vacía. Sin `almacenId`, trae solo las líneas de los almacenes del usuario;
- la matriz de stock de un modelo con el `almacenId` de otra sede da 400 en `almacenId`, como uno inexistente. Sin él, suma solo los almacenes del usuario;
- el detalle de un movimiento da 404 si ninguna de sus líneas es de un almacén del usuario, y si no, muestra solo las suyas.

**Ventas, reportes diarios y promociones de otra sede** (cambio `completar-filtros-por-sede`):
- `GET /ventas/{id}` de una venta de otra sede y el detalle de un reporte diario de otra sede dan 404, igual que si no existieran.
- `POST /ventas/{id}/anulacion` exige la sede de la venta, como la devolución. Responde 403 `SEDE_NO_PERMITIDA` sin acceso y 409 `SEDE_INACTIVA` con la sede cerrada, antes de revertir nada.
- `GET /promociones/uso` sin `sedeId` suma solo los usos de las sedes del usuario.
- Los reportes personalizados traen solo las filas de las sedes del usuario: ver [Reportes personalizados](#reportes-personalizados-módulo-reportes).

**Ventas, cobros, precios y simuladores por sede** (cambio `limitar-ventas-por-sede`). Quien no tiene acceso a todas las sedes trabaja solo con lo de las suyas:
- corregir un reporte diario, anular un consumo del personal o cancelar un precio programado de otra sede da 403 `SEDE_NO_PERMITIDA`, igual que repetir una `Idempotency-Key` usada en una venta o un cobro de otra sede;
- **Deuda de un cliente:** su saldo y su estado de cuenta cuentan solo los documentos de las sedes del usuario, y los cobros por la parte que pagó esos documentos. Dos personas pueden ver saldos distintos del mismo cliente. El límite de crédito se comprueba con la deuda total, y el 422 `LIMITE_CREDITO` trae `saldo` solo con acceso a todas las sedes;
- **Cobrar:** solo documentos de sus sedes. Leer un cobro de otra sede da 404. En el detalle de un cobro, lo aplicado a otra sede muestra solo el monto. Anularlo exige la sede del cobro y las de sus documentos;
- **Promociones:** ve las que no tienen sede y las que incluyen alguna de las suyas; las demás dan 404. Cambiarlas exige acceso a todas sus sedes, y crear o cambiar una sin sede, a todas las de la empresa;
- **Campañas:** ve solo las promociones que puede ver, y al editar se conservan las demás. Vincular, quitar o cancelar exige poder cambiar las promociones afectadas. Los resultados cuentan las ventas de sus sedes;
- **Simuladores:** parten de las ventas de sus sedes. Un escenario recuerda con qué sedes se calculó, se compara con lo vendido en ellas y solo existe para quien las tiene todas. Los guardados antes de este cambio cuentan como de todas las sedes;
- **Modo de ventas:** cambiarlo sin `sedeId` exige acceso a todas las sedes, también por `/parametros/MODO_VENTAS`;
- «acceso a todas las sedes» es el permiso `CONFIGURACION:TODAS_LAS_SEDES`. Para las promociones sin sede y el modo de ventas de la empresa no basta con tener asignadas todas, tampoco en una empresa de una sola sede;
- el cupo restante de una promoción y los usos de un cupón son de toda la empresa, porque hacen falta para vender: se ven sin detalle de sede;
- en la mesa de ayuda, la ficha del contacto trae las últimas ventas y el saldo del cliente en sus sedes.

**Cambiar almacenes y mover stock.** Con un almacén de una sede sin acceso responden 403 `SEDE_NO_PERMITIDA`, sin guardar nada:

- editar, activar o desactivar el almacén. Mudarlo exige acceso a la sede actual y a la nueva;
- ingresos (también masivos y por archivo), salidas, transferencias y ajustes. En una sede cerrada responden 409 `SEDE_INACTIVA`;
- revertir un movimiento, que exige las sedes de todas sus líneas;
- repetir una `Idempotency-Key` usada en otra sede.

Los niveles de ubicación son de toda la empresa: los cambia quien tiene acceso a todas las sedes.

**Disponibilidad en otras sedes.** `GET /inventario/productos/{productoId}/disponibilidad` detalla almacén y ubicación (`otrosLugares`) solo en las sedes del usuario. De las demás da el total por sede en `otrasSedes` (`sedeId`, `sede`, `cantidad`), sin almacén ni ubicación, para poder pedir un traslado. Con acceso total, `otrasSedes` viene vacío y `otrosLugares` cubre todo. `enTransito` muestra solo los traslados con origen o destino en una sede del usuario, y `totalEmpresa` sigue contando todo el stock y todo el tránsito. El 422 `STOCK_INSUFICIENTE` de una venta sigue la misma regla: `lugaresConStock` con el detalle de las sedes del usuario y `otrasSedes` con el total de las demás.

Las vistas de una sola sede (lista de faltantes, grilla de asistencia, planilla por hacer, cuentas por pagar por antigüedad) siguen usando la sede indicada o la sede por defecto.

**Administración de sedes** (`CONFIGURACION:SEDES`):
- `PUT /api/v1/sedes/{sedeId} {nombre, direccion, telefono, principal}` edita la sede; el código no cambia. Con `principal: true` la vuelve la sede principal y la anterior deja de serlo; una sede inactiva no puede serlo (409 `SEDE_INACTIVA`).
- `PATCH /api/v1/sedes/{sedeId}/estado {activo}` desactiva la sede si no es la principal, no tiene cajas abiertas ni traslados sin recibir y sus almacenes están en cero. Si no, responde 409 `SEDE_CON_PENDIENTES` con `motivos` (`PRINCIPAL`, `CAJA_ABIERTA`, `STOCK`, `TRASLADOS`). Al desactivarse, sus almacenes quedan inactivos, la tienda web deja de ofrecer su recojo y sus zonas, y sus usuarios la pierden: quien la tenía por defecto pasa a otra de sus sedes o a la principal.
- Reactivarla respeta el límite `SEDES` del plan (422 `LIMITE_PLAN`). Sus almacenes siguen inactivos y nadie la recibe asignada.
- Un almacén no se crea, reactiva ni muda a una sede inactiva (409 `SEDE_INACTIVA`), y un almacén con stock no cambia de sede (409: primero se traslada la mercadería). **Cambio incompatible** (`cuadrar-stock-al-revertir-y-mudar`, #40): tampoco cambia de sede mientras siga en camino un traslado que salió de él (409: primero se recibe o se anula), porque al anularlo la mercadería vuelve ahí.

## Productos con stock (módulo `INVENTARIO`)

Cambio `listar-productos-con-stock`. `GET /api/v1/inventario/existencias?sedeId&q&categoriaId&estado&porReponer&sinPrecio&pagina&tamano` (`INVENTARIO:VER`; no pide `VENTAS:CREAR`) da una tarjeta por producto suelto y otra por modelo, con el stock de la sede. Sin `sedeId` usa la sede del usuario; una sede que no puede ver responde 403 `SEDE_NO_PERMITIDA`.

- `q` busca como `/ventas/productos`. Si es el código o el código de barras de un producto, trae solo ese producto y `exacto: true`; una variante sale como tarjeta `PRODUCTO` con su nombre completo y su `modeloId`. El código de un modelo trae la tarjeta del modelo, también con `exacto: true`. Lo leído tiene que cumplir los demás filtros: un producto que ya no se vende no entra si se piden los activos.
- `estado` es `ACTIVOS` (por omisión) o `INACTIVOS`; otro valor da 400. Un modelo sale según su propio estado: activo, entre los activos con sus variantes activas; inactivo, entre los inactivos. Las variantes inactivas de un modelo activo no salen. `categoriaId` incluye sus subcategorías. `porReponer=true` deja los productos cuyo stock en los almacenes activos de la sede no llega a su mínimo, y los modelos con alguna variante así. `sinPrecio=true` deja las tarjetas que quedan sin precio en la sede: un producto marcado sin precio que tiene precio propio en la sede no entra, y un modelo entra solo si todas sus variantes quedan sin precio. `sinPrecio=false` trae las demás. Los filtros se aplican antes de paginar: `total` cuenta tarjetas. `tamano` va hasta 100.
- La respuesta es `{contenido, total, pagina, tamano, exacto, sedeId, almacenTiendaId}`. `almacenTiendaId` es el almacén de tienda activo de la sede (el primero por código), para saber adónde ingresar sin `ALMACENES:VER`; falta si la sede no tiene.
- Cada tarjeta trae `id`, `tipo` (`PRODUCTO` o `MODELO`), `codigo`, `nombre`, `unidad`, `categoriaId`, `activo`, `precio` y `sinPrecio`, `fotoId` y `fotoProductoId`, `stockTienda`, `stockSede`, `stockMinimo` y `porReponer`. Un modelo trae además `variantes` (cuántas, del estado del modelo); la variante leída por código, `modeloId`. Los que esperan precio traen `creadoPor {id, nombre}` y `creadoEn`; si quien lo creó ya no está activo o su nombre no se puede leer, `creadoPor` llega sin nombre. Los campos que no aplican no vienen.
- `stockTienda` es lo que se puede vender en los almacenes de tienda de la sede: no cuenta lo que está en una ubicación. `stockSede` es todo lo que hay en sus almacenes activos. El precio es el de la sede o, si no tiene, el de la ficha; falta si espera precio y no tiene precio en la sede. En un modelo: el menor precio de sus variantes, la foto de la primera variante que tenga, la suma del stock con las variantes en negativo en 0, la suma de los mínimos, y `porReponer` si alguna variante lo está.
- No trae costos ni márgenes.

## Ingreso por archivo (módulo `INVENTARIO`)

`POST /api/v1/inventario/ingresos/csv` recibe un CSV en UTF-8 con las columnas `codigo,cantidad[,costo]` y cabecera opcional. Es todo o nada: con un error responde 422 con `errores: [{linea, campo, mensaje}]` y no carga ninguna línea.

- **Separador:** punto y coma si aparece en la primera línea con texto; si no, coma. Todo el archivo usa el mismo.
- **Decimales:** con punto y coma valen `7.5` y `7,5`. Con coma, solo `7.5`.
- **Números dudosos:** en un archivo con punto y coma, `1,234` da error, porque podría ser 1234 o 1.234. También `1.234,50` y `1,234.50`. `1.234` vale 1.234, salvo que el archivo use coma decimal en otro número: entonces también da error. Para escribirlo sin duda: `1234` o `1,2340`.
- **Precisión:** hasta 3 decimales en la cantidad y 4 en el costo. Con más da error, porque se guardaría redondeado.
- **Cabecera:** `codigo`, `cantidad` y, si está, `costo`, en ese orden. Con otro orden o nombre da error, para no cruzar la cantidad y el costo.
- **Columnas:** dos o tres, y no más que las de la cabecera. Las vacías al final se aceptan.

En un archivo con coma no se distingue una coma decimal de un separador: `ACE-01,7,5` es una línea válida de tres columnas, cantidad 7 y costo 5. Con la cabecera `codigo,cantidad` da error.

## Traslados entre sedes (módulo `INVENTARIO`)

Llevan mercadería de una sede a otra con seguimiento. Entre almacenes de una misma sede se sigue usando `POST /api/v1/inventario/transferencias`; entre sedes distintas esa transferencia responde 409 `TRASLADO_REQUERIDO`, o 403 a quien no tiene acceso a las dos.

- `POST /api/v1/inventario/traslados {almacenOrigenId, ubicacionOrigenId?, sedeDestinoId, fecha?, observacion?, solicitudId?, lineas: [{productoId, cantidad}]}` (`INVENTARIO:TRASLADAR` y acceso a la sede de origen) despacha. El stock sale del almacén de origen y el traslado queda `EN_TRANSITO` con el número `TR-<código de sede>-000001`, correlativo por sede de origen. Si falta stock responde 409 `STOCK_INSUFICIENTE` con `faltantes`; si el destino es la misma sede, 400.
- `POST /traslados/{id}/recepcion {almacenDestinoId?, fecha?, lineas: [{lineaId, cantidadRecibida, motivoDiferencia}]}` (`INVENTARIO:RECIBIR` y acceso a la sede de destino) ingresa lo recibido; por defecto va al almacén TIENDA. Una línea no indicada llega completa. Si se recibe menos, el motivo es obligatorio (`FALTANTE`, `DANADO`, `OTRO`) y el traslado queda `RECIBIDO_CON_DIFERENCIAS`; si no, `RECIBIDO`. No se recibe más de lo despachado (400), y la recepción bloquea el traslado para que no se reciba dos veces.
- `POST /traslados/{id}/anulacion {motivo}` devuelve el stock al almacén de origen y deja el traslado `ANULADO`. Un traslado recibido no se anula (409): se corrige con otro traslado.
- `GET /traslados?estado&sedeId&desde&hasta` y `GET /traslados/{id}` muestran los traslados que salen de las sedes del usuario o van hacia ellas. **Cambio incompatible** (#41): el detalle de uno que no sale de esas sedes ni va hacia ellas responde 404, igual que uno inexistente; recibirlo o anularlo sigue dando 403. `GET /traslados/perdidas?desde&hasta&sedeOrigenId&sedeDestinoId` lista lo que no llegó, valorizado al costo del despacho.
- `POST /solicitudes-traslado {sedeSolicitanteId?, sedeOrigenId, observacion?, lineas}` pide mercadería a otra sede. La sede de origen la atiende despachando con `solicitudId` (puede enviar otras cantidades) y la solicitud queda `ATENDIDA`, o la rechaza con `POST /solicitudes-traslado/{id}/rechazo {motivo}`. Quien pidió la cancela con `POST /solicitudes-traslado/{id}/cancelacion`. `GET /solicitudes-traslado?estado&sedeId` las lista.

**Stock y costo.** Lo que está en tránsito no está en ningún almacén ni en la tienda web. La disponibilidad de un producto lo muestra aparte en `enTransito` (con su sede de destino) y lo suma en `totalEmpresa`. Los movimientos usan los motivos `TRASLADO_ENVIO`, `TRASLADO_RECEPCION` y `TRASLADO_ANULACION`, con el número del traslado como documento en el kárdex. La recepción y la anulación ingresan al costo guardado al despachar y no cambian el costo promedio. La diferencia no genera movimiento: ya salió en el despacho.

**Antes de volver a una versión anterior** del sistema, reciba o anule los traslados `EN_TRANSITO`: la versión anterior no los conoce y esa mercadería no estaría en ningún almacén.

## Precio por sede (módulo `PRECIOS`)

Un producto o variante puede tener un precio propio en una sede; sin él, en esa sede rige el precio base.

- `GET /api/v1/productos/{productoId}/precios-sede` (`PRECIOS:VER`) lista los precios propios en las sedes del usuario, con sus cambios programados.
- `PUT /api/v1/productos/{productoId}/precios-sede/{sedeId} {precio, motivo?, desde?}` (`PRECIOS:CAMBIAR` y acceso a la sede) fija o cambia el precio, que debe ser mayor que cero. Con `desde` futuro lo programa.
- `DELETE /api/v1/productos/{productoId}/precios-sede/{sedeId}?motivo` lo quita: vuelve a regir el precio base.
- `GET /api/v1/precios/productos/{id}/historial?sedeId` filtra el historial por sede. Cada cambio de un precio de sede queda con la sede, el anterior, el nuevo (vacío al quitarlo), el origen y el usuario.
- `POST /api/v1/precios/lotes` y `/lotes/simulacion` aceptan `sedeId`: el lote parte del precio vigente en la sede y cambia el precio de esa sede, no el base.
- `GET /api/v1/precios/margen-bajo?sedeId` evalúa cada producto con su precio en la sede.

El precio de la sede se usa en el precio propuesto de la venta detallada, en las promociones de esa sede y en la tienda web, según la sede de la forma de entrega elegida. Un pedido web y su venta conservan el precio guardado en el pedido. La rentabilidad parte de las ventas registradas, que ya llevan ese precio. Sin el módulo `PRECIOS` activo no hay precios de sede.

## Avisos por sede

Cada aviso lleva la sede de su origen: cuentas por cobrar y por pagar, gastos fijos, alquileres, préstamos y pedidos web. Un usuario ve, además de lo que permiten sus permisos, los avisos de sus sedes. Los avisos sin sede (tributos, suscripción, fechas especiales, cobros en línea, gastos de toda la empresa) solo los ve quien tiene acceso a todas las sedes. Los tickets de la mesa de ayuda siguen solo los permisos de la mesa y su responsable. La bandeja, sus totales y el resumen diario siguen esta regla.

## Comparativo de sedes (módulo `VENTAS`)

`GET /api/v1/sedes/comparativo?desde&hasta&sedeId` (`VENTAS:REPORTE`) compara las sedes del usuario en un rango de hasta 366 días (por defecto, del 1 del mes a hoy). `sedeId` puede repetirse para comparar solo algunas. Cada fila trae:
- ventas netas de anulaciones (detalladas y reportes diarios), número de ventas detalladas y ticket promedio;
- margen bruto de las ventas detalladas confirmadas y `ventaSinCosto` (ver abajo);
- suma de las diferencias de los cierres de caja;
- valor del stock actual al costo promedio;
- traslados enviados, recibidos y perdidos, en unidades y valor.

**Margen bruto.** Suma, producto por producto de cada venta, lo vendido después de descuentos y cupón menos el costo con que el producto salió del inventario. Un producto que salió con costo 0 o sin movimiento no tiene costo, como en la [rentabilidad](#simuladores-módulo-simuladores): su venta no suma en el margen y va a `ventaSinCosto`. Si una sede solo vendió productos sin costo, su `margenBruto` llega vacío; el total suma el de las sedes que lo tienen, y `ventaSinCosto` el de todas. Una sede sin ventas detalladas tiene margen 0. El cargo de envío de un pedido web cuenta en las ventas de la sede, pero no en el margen. Una venta devuelta por completo no cuenta en el margen, y las devoluciones parciales no se descuentan. Ejemplo: 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo dan ventas 450.00, margen 180.00 y `ventaSinCosto` 50.00; un pedido web con un polo y 8.00 de envío da ventas 48.00 y margen 18.00.

**Al actualizar** (cambio `margen-reportes-sin-costo`). El margen de las sedes baja donde hubo ventas sin costo, que antes contaban como costo 0, y en los pedidos web, cuyo envío antes contaba como ganancia. `ventaSinCosto` explica la primera parte.

Hay además una fila `total`. Un indicador cuyo módulo no está activo (`CAJA` o `INVENTARIO`) sale vacío y figura en `noDisponibles`; sin `INVENTARIO`, `ventaSinCosto` también sale vacío. Sin `INVENTARIO:COSTOS` salen vacíos el margen bruto, `ventaSinCosto`, el valor del stock y los tres valores de los traslados, también en el total, y `ocultos` los nombra: `MARGEN_BRUTO` (que incluye `ventaSinCosto`), `VALOR_STOCK` y `VALOR_TRASLADOS`. Las unidades trasladadas sí llegan. Las sedes inactivas aparecen solo si tuvieron movimiento y el usuario tiene acceso a todas.

## Permiso para ver costos y ganancia (módulo `INVENTARIO`)

`INVENTARIO:COSTOS` permite ver los costos y la ganancia en el [comparativo de sedes](#comparativo-de-sedes-módulo-ventas), en los [reportes personalizados](#reportes-personalizados-módulo-reportes) y en la rentabilidad. También en el kárdex, los movimientos y los traslados. Existe en todos los planes, porque el inventario está en todos.

**Al actualizar.** El rol Administrador lo recibe solo. Los demás roles dejan de ver costos y ganancia, en los reportes y en el inventario, hasta que se les dé: hay que dárselo a la contadora. Los reportes guardados no cambian. Después de desplegar conviene revisar el log: si la sincronización de una empresa falla queda un aviso, y su Administrador no recibe el permiso hasta el siguiente arranque.

**En el inventario,** los campos de costo faltan en la respuesta cuando la persona no puede verlos, tanto al consultar como al registrar, recibir o anular:
- **Productos y modelos:** `costo`, `margen`, `margenPorcentaje` y la advertencia `MARGEN_NEGATIVO`. Aquí también los ve quien tiene `INVENTARIO:PRECIOS`.
- **Movimientos y kárdex:** `costoUnitario` y `costoPromedio`. Quien tiene `INVENTARIO:INGRESAR` puede anotar el costo de un ingreso, pero la respuesta no se lo devuelve.
- **Traslados y sus pérdidas:** `costoUnitario`, `costoDiferencia` y `costoTotal`. Las cantidades llegan siempre.

**Lo que no cubre.** La pantalla Precios muestra costos con `PRECIOS:VER` o con `PRECIOS:CAMBIAR`. La exportación de datos de la empresa es completa, y las campañas y los simuladores siguen con sus permisos. Las compras muestran lo que se pagó: las fuentes de reportes, con `COMPRAS:VER`; los pedidos y las recepciones, también a quien anota o recibe. Quien tiene `CAJA:VER` ve cuánto salió de la caja para pagar una compra: si fue de un solo producto, junto con las unidades del kárdex puede calcular su costo.

## Productos sin precio y permiso de precios (módulo `INVENTARIO`)

**Costo y precio opcionales.** `POST /api/v1/productos` sin `precio` crea el producto sin precio, y sin `costo`, con costo 0. Se puede comprar, ingresar, contar y trasladar, pero no vender. La ficha trae `sinPrecio: true` y no trae `precio`, `margen` ni advertencias. Fijarle cualquier precio lo completa, también 0, que sirve para lo que se regala. Un producto con precio no vuelve a quedar sin él: en `PUT /productos/{id}`, un costo o un precio que no se envía conserva su valor.

**Permiso `INVENTARIO:PRECIOS`.** Poner o cambiar el costo o el precio de un producto o de un modelo pide este permiso, además de `INVENTARIO:EDITAR`. Sin él, una solicitud que trae cualquiera de los dos responde 403 `ACCESO_DENEGADO` sin guardar nada, aunque el valor sea el mismo. El precio propio de una variante responde 403 `PERMISO_DENEGADO`. El rol Administrador recibe el permiso; a los demás roles hay que dárselo. La pantalla Precios sigue con `PRECIOS:CAMBIAR`.

**Los que esperan precio.** `GET /api/v1/productos?sinPrecio=true` (`INVENTARIO:VER`) los lista. Con `creadoPor` (`id` y `nombre`) y `creadoEn` se sabe quién creó cada uno y cuándo. El `nombre` viene solo en esta lista, y falta si esa persona ya no es un usuario activo. `sinPrecio=false` deja solo los que tienen precio.

**Dónde se nota:**
- **Ventas:** una línea sin precio base ni precio propio en la sede responde 422 `PRODUCTO_SIN_PRECIO` con `productoId`, también en `POST /ventas/calculo`. Escribir el precio en la línea no lo evita.
- **Tienda web:** se puede publicar antes, pero no aparece hasta tener precio base. En un carrito sale como `NO_DISPONIBLE`. De un modelo se ofrecen solo las variantes con precio.
- **Costo promedio:** si el producto no tenía costo, el primer ingreso con costo vale para todo su stock.

**Al actualizar una empresa,** los productos en 0 que nunca se vendieron quedan sin precio y los ya vendidos conservan el 0. Un modelo en 0 queda sin precio si no se vendió ninguna de sus variantes. Una venta anulada cuenta como vendida. Los pedidos web que ya estaban abiertos se entregan al precio con que se pidieron: antes de actualizar conviene revisar si alguno trae un producto en 0.

## Modelos y variantes (módulo `INVENTARIO`)

Un modelo agrupa productos que solo se distinguen por talla, color u otro atributo. Cada variante es un producto normal: tiene su código, códigos de barras, stock, kárdex, ventas, compras y precio. Leer requiere `INVENTARIO:VER` y cambiar, `INVENTARIO:EDITAR`.

**Atributos de variante** (`/api/v1/atributos-variante`). Cada empresa empieza con `TALLA` (XS a XXL) y `COLOR` (Negro, Blanco, Gris y otros).
- `POST /atributos-variante {codigo, nombre}` crea un atributo. `POST /atributos-variante/{atributoId}/valores {codigo, nombre, orden?}` agrega un valor; sin orden, va al final. Un atributo tiene hasta 100 valores, activos o inactivos: el siguiente responde 422 `DEMASIADOS_VALORES`. Un atributo que ya tenía más los conserva, pero no acepta otros.
- `PUT /atributos-variante/{atributoId}/valores/{valorId} {nombre, orden?, activo?}`: renombrar un valor renombra las variantes que lo usan, y un valor inactivo ya no sirve para generar.
- `DELETE` de un valor que usa alguna variante responde 409 `VALOR_EN_USO`: se desactiva en lugar de eliminarse.

**Modelos de producto** (`/api/v1/modelos-producto`).
- `POST /modelos-producto {codigo, nombre, descripcion, categoriaId, unidad, precio, costo, atributos: ["TALLA","COLOR"]}` crea un modelo con 1 a 3 atributos. El `precio` y el `costo` son opcionales: sin precio, sus variantes se generan sin precio.
- `PUT /modelos-producto/{modeloId}` lleva a las variantes el nombre, la descripción, la categoría y la unidad del modelo, y, si se envía, su precio a las variantes sin precio propio y su costo a las que tienen costo 0. El cambio de precio queda en el historial de precios con origen `MODELO`. Los atributos no cambian si el modelo ya tiene variantes (409 `MODELO_CON_VARIANTES`).
- `PATCH /modelos-producto/{modeloId}/estado {activo: false}` desactiva el modelo y todas sus variantes; una variante de un modelo inactivo no se puede activar (422 `MODELO_INACTIVO`).
- `POST /modelos-producto/{modeloId}/variantes/generacion {valores: {"TALLA": ["S","M"], "COLOR": ["NEG"]}}` crea un producto por cada combinación que aún no existe. El código es el del modelo más los códigos de los valores (`POLO-BAS-M-NEG`), y el nombre es el del modelo más los nombres de los valores ("Polo básico M Negro"). La respuesta lista las `creadas` y las `omitidas` con su motivo: `CODIGO_EXISTENTE`, `CODIGO_LARGO` o `LIMITE_PLAN` (cada variante cuenta para el límite PRODUCTOS y se crea lo que cabe). Más de 200 combinaciones nuevas a la vez responde 422 `DEMASIADAS_VARIANTES`. Antes de armar las combinaciones se calcula cuántas pide (el producto de los valores elegidos): si pasa de 200 más las variantes que ya tiene el modelo, responde ese mismo 422 sin armarlas, con `cantidad` = combinaciones pedidas. Más de 100 códigos para un atributo responde 400 en `valores`.
- `PUT /modelos-producto/{modeloId}/variantes/{varianteId}/precio-propio {precio}` da a la variante un precio propio, que el precio del modelo ya no toca. `DELETE` sobre la misma ruta lo quita y la variante vuelve al precio del modelo; si el modelo no tiene precio, responde 422 `MODELO_SIN_PRECIO`. El id de la variante es el de su producto. Cambiar a mano el precio de una variante también lo deja como propio.
- Al editar una variante con `PUT /productos/{id}`, su nombre, descripción, categoría y unidad siguen siendo los del modelo.

**Búsqueda.** `GET /api/v1/productos?q=` exige que cada palabra esté en el código o en el nombre, sin distinguir tildes ni mayúsculas, así que "polo basico negro m" encuentra "Polo básico M Negro". `modeloId=` filtra por modelo. Cada producto trae `modeloId`, `atributos` (`[{atributo, codigo, nombre}]` en el orden del modelo) y `precioPropio`.

**Matriz de stock.** `GET /api/v1/modelos-producto/{modeloId}/matriz-stock?almacenId=` devuelve el primer atributo en filas, el segundo en columnas y una matriz por cada valor del tercero. Entran solo los valores que usa alguna variante. Cada celda trae la variante, su `estado` (`ACTIVA`, `INACTIVA` o `NO_EXISTE`) y su stock, en el almacén indicado o en todos los de las sedes del usuario. Trae también el total por fila, por columna, por matriz y del modelo. Antes de armarla se cuentan sus celdas (filas × columnas × matrices, incluidas las combinaciones que no existen): más de 5000 responde 422 `MATRIZ_DEMASIADO_GRANDE` con `celdas`.

## Plano de almacenes para el visor 3D (módulo `ALMACENES`)

La API entrega el plano de cada almacén con su stock para que un frontend lo dibuje en 3D, y permite armarlo. El visor queda fuera del backend.

**Coordenadas.** Todo va en metros, en un sistema diestro con **y hacia arriba**, el mismo de Three.js y glTF:
- x es el ancho y z es la profundidad, con el origen en la esquina del almacén;
- la posición `espacio {x, y, z}` de una ubicación se mide desde el origen de su ubicación padre, en los ejes del padre ya girado. Si es de primer nivel, se mide desde la esquina del almacén;
- `giro` está en grados sobre el eje vertical, antihorario visto desde arriba, y se suma al del padre. Con 90°, el eje x local apunta hacia −z.
- **Aviso:** las coordenadas guardadas antes de este cambio en ubicaciones de segundo nivel en adelante pasan a leerse como relativas a su padre.

**Límites del `espacio`.** Valen en la creación, la edición y el plano. Un valor fuera de ellos responde 400 `VALIDACION` con el campo (por ejemplo `espacio.y` o `ubicaciones[2].espacio.giro`):
- posición entre −1000 y 1000;
- medidas mayores que cero y hasta 1000, con hasta 3 decimales;
- giro de 0 a menos de 360, con hasta un decimal;
- la posición (x, y, z) y las medidas (ancho, alto, profundidad) van completas o vacías.

**Armar el plano** (`ALMACENES:EDITAR`):
- `PUT /api/v1/almacenes/{id}/medidas {ancho, alto, profundidad}` exige las tres, y `DELETE` sobre la misma ruta las quita. `GET /almacenes/{id}` devuelve `medidas`.
- `PUT /api/v1/almacenes/{almacenId}/ubicaciones/{ubicacionId} {nombre, espacio}` reemplaza el nombre y el espacio. El código, el nivel y el padre no cambian: si vienen distintos, responde 400 en ese campo. Para reubicar mercadería se crea otra ubicación y se transfiere.
- `PUT /api/v1/almacenes/{id}/plano {ubicaciones: [{id, espacio}]}` guarda hasta 500 ubicaciones. Se aplica completo o no se aplica.
- Un almacén desactivado responde 422 `ALMACEN_INACTIVO`.

**Ver el plano** (`ALMACENES:VER` e `INVENTARIO:VER`):
- `GET /api/v1/inventario/almacenes/{id}/plano` devuelve:
  - `medidas` y los `niveles`;
  - cada ubicación, activa o inactiva, con su `espacio` relativo, `posicionAbsoluta` y `giroAbsoluto` (nulos si ella o un antecesor no tiene posición);
  - su stock `propio` y `conHijas` (`unidades` y `productos` distintos);
  - el stock `sinUbicacion` del almacén.
- `?productoId=` agrega `producto {total, sinUbicacion, ubicaciones: [{ubicacionId, cantidad}]}`. Un producto inexistente responde 400 en `productoId`.
- `GET /api/v1/inventario/almacenes/{almacenId}/ubicaciones/{ubicacionId}/productos?pagina&tamano` lista, con hasta 100 por página, los productos de la ubicación y de sus hijas. Cada uno lleva la ubicación exacta, y se ordenan por ruta y luego por nombre.

**Sedes.**
- El plano, los productos y la búsqueda responden 404 si el almacén es de una sede sin acceso, igual que si no existe.
- Medidas, plano y crear, editar, activar o desactivar una ubicación exigen la sede del almacén (403 `SEDE_NO_PERMITIDA`). Desactivar se permite aunque la sede esté cerrada.

## Afectación al IGV y unidades SUNAT (catálogo)

**Afectación al IGV.** Cada producto y cada modelo tiene `afectacionIgv`: `GRAVADO` (por defecto), `EXONERADO` o `INAFECTO`. Se indica al crear o editar en `/api/v1/productos` y `/api/v1/modelos-producto`; al editar sin indicarla se conserva. Otro valor responde 400 `VALIDACION` en `afectacionIgv`. El precio de un producto gravado incluye el IGV.
- Las variantes generadas toman la afectación del modelo y una variante puede cambiar la suya con `PUT /productos/{id}`. Si después cambia la del modelo, la toman las variantes que tenían la anterior; la que se cambió a mano conserva la suya.
- Cambiar la afectación no toca los comprobantes ya emitidos, que guardan la suya. Al migrar, los productos y modelos existentes quedan `GRAVADO`.

**Código SUNAT de las unidades.** Cada ítem de `UNIDAD_MEDIDA` lleva en `atributos.codigoSunat` su código del catálogo 03 de SUNAT (`NIU` unidades, `KGM` kilos, `LTR` litros, `MTR` metros, `BX` cajas, `PK` paquetes). Las unidades de la plataforma traen su código.
- Una unidad propia creada sin código queda `NIU`; un código indicado tiene 2 o 3 letras o dígitos en mayúsculas (si no, 400 en `codigoSunat`). Al editarla sin código, se conserva.
- Al migrar, las unidades existentes reciben el suyo (`UND`→`NIU`, `KG`→`KGM`, `LT`→`LTR`, `PAQ`→`PK`) y las demás quedan `NIU`.

## Cuentas por cobrar (módulo `VENTAS`)

Cada venta con pago "a cuenta" genera un documento por cobrar con vencimiento. El saldo del cliente es siempre la suma de los saldos de sus documentos. Las rutas están en `/api/v1/cuentas-por-cobrar`.

| Permiso | Permite |
|---|---|
| `VENTAS:COBRAR` | Registrar cobros (a documentos elegidos o a los más antiguos; acepta `Idempotency-Key`) |
| `VENTAS:ANULAR` | Anular un cobro con motivo. No hace falta tener también `VENTAS:COBRAR`, pero consultar el cobro pide `VENTAS:COBRAR` o `VENTAS:CUENTAS` |
| `VENTAS:CUENTAS` | Ver documentos, el estado de cuenta de un cliente y la antigüedad de la deuda |

| Parámetro | Por defecto | Uso |
|---|---|---|
| `PLAZO_CREDITO_DIAS` | `30` | Días entre la emisión y el vencimiento de un documento (por empresa o por sede) |

- **Límite de crédito:** el cliente puede tener un límite opcional (`limiteCredito` al crearlo o editarlo; `quitarLimiteCredito` lo quita). Una venta que lo supere se rechaza con `LIMITE_CREDITO`.
- **Anulación de ventas:** una venta a cuenta con cobros vigentes no se anula (`VENTA_CON_COBROS`); primero hay que anular sus cobros.
- **Caja:** los cobros en efectivo y sus anulaciones entran a la caja cuando el módulo `CAJA` está contratado. La anulación sale de la sesión donde entró el cobro, si sigue abierta, sin importar quién anula ni qué caja indique; si ya cerró, de la caja que corresponda a quien anula. No cuentan como ventas en el cuadre de REPORTE_DIARIO.
- **Antigüedad:** saldo por cliente en tramos de por vencer, 1–30, 31–60, 61–90 y más de 90 días vencidos.
- **Recálculo:** el operador puede recalcular los saldos de una empresa desde sus documentos con `POST /api/v1/plataforma/empresas/{empresaId}/recalculo-saldos`.

Al migrar la base de una empresa ya aprovisionada se vuelven a sincronizar sus módulos, así el Administrador recibe los permisos nuevos de un módulo que ya tenía contratado.

## Devoluciones y comprobante pedido en la venta (módulo `VENTAS`)

**Comprobante pedido.** `POST /api/v1/ventas` acepta `comprobante`: `BOLETA`, `FACTURA` o `NINGUNO` (otro valor: 400 `VALIDACION`). Sin él, se usa la forma de emisión de la sede. La entrega de un pedido web (`POST /api/v1/pedidos-web/{id}/entrega`) acepta además `cliente` (`tipoDocumento`, `numeroDocumento`, `nombre`), que se usa si ya existe con ese documento o se crea, por ejemplo para facturar a un RUC. Si facturación rechaza el comprobante pedido, la venta entera se revierte: stock, caja y documento por cobrar.

**Devolución parcial.** `POST /api/v1/ventas/{id}/devoluciones` (permiso `VENTAS:ANULAR`) con `{lineas: [{lineaId, cantidad}], motivo, almacenId?, cajaId?}`. El `lineaId` es el `id` de cada línea en la vista de la venta, que muestra `cantidadDevuelta` por línea y la lista `devoluciones`.
- Pedir más de lo vendido menos lo ya devuelto responde 422 `CANTIDAD_EXCEDE_VENDIDO` con `disponible`. Una venta cargada a planilla del personal no admite devoluciones (422 `DEVOLUCION_NO_PERMITIDA`).
- Cada línea vale su importe neto (descuento de línea y cupón repartido) por la cantidad devuelta. El cargo de envío no se devuelve.
- El stock vuelve con un ingreso `DEVOLUCION_VENTA` al almacén indicado o al de la venta, al costo de la salida. El almacén debe ser de la sede de la venta (si no, 400 en `almacenId`).
- Reembolso: primero baja lo no cobrado del documento por cobrar y el saldo del cliente; el resto sale de caja como egreso en efectivo con origen `DEVOLUCION_VENTA`. Una venta con algún pago en línea no se reembolsa en caja: la respuesta avisa que el reembolso queda pendiente. Una devolución no libera el uso de cupones ni promociones.
- Devolver todo lo que queda deja la venta `DEVUELTA`: ya no se devuelve ni se anula (409). Anular una venta con devoluciones anula solo lo que queda.
- Auditoría `VENTAS.VENTA_DEVUELTA`.

**En los reportes.** Las devoluciones restan en su fecha: en el resumen de ventas (total, canal y medios, con `devoluciones` por día) y en `VENTAS_LINEAS` (filas con `tipo` `DEVOLUCION` y montos negativos). Hay una fuente nueva, `VENTAS_DEVOLUCIONES`, y `VENTAS` trae la columna `devuelto`. Una venta `DEVUELTA` sigue contando en su fecha y las devoluciones de una venta anulada no restan. `VENTAS_PAGOS` y el margen del comparativo de sedes no descuentan devoluciones.

## Descuento a mano y aviso de deuda (módulo `VENTAS`)

**Lista de ventas.** `GET /api/v1/ventas` (`VENTAS:VER`) trae, por páginas de hasta 100, las ventas detalladas de una sede (`sedeId`; sin él, la sede por defecto del usuario), de la más reciente a la más antigua.

- Cada fila trae `numero`, `fechaHora`, `cliente` o `empleado`, `productos` (cuántos distintos), `pagos`, `total`, `estado`, `conDevolucion`, `canal` y `comprobante`. No hay importes acumulados: el total vendido sigue en `GET /ventas/resumen`.
- Filtros: `medioPago` y `estado` (`CONFIRMADA`, `ANULADA`, `DEVUELTA` o `ANULADAS_Y_DEVUELTAS`, que incluye las que tienen alguna devolución).
- Sin fechas trae las de hoy, según la hora de Perú. Otra fecha en `desde` u `hasta` exige además `VENTAS:REPORTE` (403 `ACCESO_DENEGADO`), con un rango de hasta 92 días.

**Venta por su número.** `GET /api/v1/ventas/busqueda?numero=` (`VENTAS:VER`) encuentra una venta de la sede, de cualquier fecha, por su número (`1396`) o el de su comprobante (`B001-84`), sin importar mayúsculas ni espacios. Una nota de crédito lleva a la venta que corrige. Responde con la misma fila de la lista, o 404 si no existe o es de otra sede. Los comprobantes necesitan el módulo FACTURACION activo.

**Buscar productos para vender.** `GET /api/v1/ventas/productos` (`VENTAS:CREAR`) busca los productos activos por `q` (palabras del código o del nombre, o el código de barras) y `categoriaId`, con el precio de la sede y el stock del almacén que usaría la venta. No trae costos.

- Cada tarjeta es un producto suelto (en `productos`) o un `modelo`, con su precio más bajo, su stock sumado, cuántas variantes tiene y cuántas coinciden. Si coinciden solo algunas y son 6 o menos, vienen en `productos`. Con `modeloId` trae todas las variantes activas.
- Una palabra de un solo carácter debe ser una palabra completa del nombre: `polo m` encuentra la talla M. Un texto igual a un código o código de barras trae solo ese producto, con `exacto: true`.
- `sinPrecio: true` marca los que todavía no se pueden vender. `stock` es lo que la venta puede sacar: no cuenta lo que está en una ubicación del almacén. Si es 0 o menos, `otrosLugares` dice dónde hay: las ubicaciones del almacén de la venta, los demás almacenes de la sede por su nombre y las otras sedes con su total.
- **El cajero ya no necesita `INVENTARIO:VER` para vender.** Con `VENTAS:CREAR` consulta también `GET /categorias` y las fotos de los productos. Los roles que ya tienen `INVENTARIO:VER` lo conservan hasta que alguien se lo quite. Ese permiso abre el módulo de inventario: fichas, kárdex y stock de todos los almacenes.

**Descuento a mano.** Una línea con `descuento` mayor que cero, o con un `precioUnitario` menor al vigente en la sede, pide el permiso `VENTAS:DESCONTAR`, además de `VENTAS:CREAR`. Rige en `POST /api/v1/ventas` y en `POST /api/v1/ventas/calculo`. Sin el permiso responde 403 `ACCESO_DENEGADO` con el campo de la línea en `errores`, y no se registra nada. Un precio igual o mayor, un descuento de 0, las promociones, los cupones y el descuento de personal no lo piden. El rol Administrador recibe el permiso; a los demás roles hay que dárselo.

**Aviso de deuda.** `superaProximoPago` viene en `true` cuando lo cargado al sueldo de una persona, sumado a lo que tiene por descontar, pasa de su próximo pago estimado. Aparece al registrar la venta y al anotar un consumo del personal. El cálculo previo no lo trae, para que nadie averigüe un sueldo probando montos. Tampoco viene al consultar la venta ni al repetirla con la misma `Idempotency-Key`. Es solo un aviso: no impide la operación ni muestra el sueldo, el pago estimado o la deuda.
- El próximo pago es el sueldo vigente, con sueldo fijo, o los ingresos del último periodo regular confirmado, si cobra por día.
- Si el campo no viene, o no lo supera o no se pudo estimar: sin el módulo `PLANILLA`, sin periodos confirmados, sin sueldo o con pago al término.

## Ventas, caja y planilla a la vez

Cuando dos personas tocan a la vez el mismo cliente, cargo, caja o reporte del día, la segunda espera a la primera y parte de lo que esta dejó:

- editar un cliente no cambia su saldo, aunque se le esté cobrando;
- un consumo del personal queda anulado o descontado, nunca las dos cosas. Si la planilla lo descontó primero, la anulación recibe `CONSUMO_DESCONTADO`; si se anuló primero, el periodo recibe `PERIODO_DESACTUALIZADO`, salvo que otros cargos pendientes cubran el descuento;
- una sesión de caja cerrada no recibe movimientos. Si una operación coincide con el cierre, la que llega primero manda: o el cierre la cuenta en el arqueo, o la operación recibe un 409 (`CONFLICTO` en ventas, entregas de pedidos web, anulaciones, devoluciones y cobros; `SESION_CERRADA` en las demás) y no deja nada registrado. Al repetirla se busca de nuevo la caja, así que en una sede sin caja obligatoria una venta o un cobro puede quedar sin caja;
- el reporte del día conserva todos los consumos y cierres de caja, también si se registran a la vez en un día sin reporte. Corregirlo reemplaza los montos declarados y conserva los consumos.

**Orden de bloqueos.** Ventas, devoluciones, anulaciones, cobros, consumos y cierres de caja bloquean lo que usan en este orden: cargo del personal, promociones con cupo, cliente, correlativo de la sede, sesión de caja, fondo de guardado, reporte del día, cuentas de dinero y productos. Una operación nueva debe seguirlo; con otro orden, dos operaciones pueden esperarse entre sí y PostgreSQL cancela una. Clientes, cargos, sesiones de caja y reportes del día se leen por primera vez ya bloqueados o se recargan después de bloquearlos.

Las operaciones de gastos fijos y alquileres piden su turno antes que la caja, el fondo y las cuentas de dinero.

Todavía no lo siguen los depósitos y retiros entre la caja y una cuenta de dinero, los pedidos web con cupo o cupón y las cuentas de una misma venta entre sí.

### Tiempo máximo de espera

Una operación que espera datos ocupados por otra ocupa una de las 5 conexiones de su empresa. Para que una operación detenida no frene a todos, cada espera dura como máximo 10 segundos (`BD_ESPERA_BLOQUEO`). El límite cuenta por espera, no por operación, y solo vale para las bases de empresa: la de control, las migraciones y las restauraciones no lo llevan.

| Respuesta | Cuándo |
|---|---|
| 409 `OPERACION_OCUPADA` | Se cumplió la espera, o la base canceló una de dos operaciones que se esperaban entre sí |
| 503 `EMPRESA_OCUPADA` | Ninguna conexión de la empresa se liberó en 30 segundos |

Las dos traen `Retry-After`. En la primera la transacción se deshace entera y se puede repetir, también con la misma `Idempotency-Key`.

**Servicios externos.** Lo que ya hizo una pasarela, el proveedor de comprobantes o un canal de mensajes se guarda aunque pase el límite: si se cortara, alguien podría devolver el dinero dos veces. Quien llame a un servicio externo debe usar `EsperaBloqueos.sinLimite(em)` antes de la llamada si guarda el resultado en la misma transacción, o al empezar la transacción que lo guarda. `EsperaPasarelaTest` lo revisa en pagos y facturación. No se usa al guardar una consulta que se puede repetir: los procesos programados comparten un hilo entre todas las empresas, y una espera sin fin los detendría.

**Avisos.** En cada instancia, una sola consulta por empresa actualiza los avisos; las demás muestran los guardados. Si una fuente está ocupada, conserva los suyos y el resumen diario espera a su próxima vuelta para salir completo.

**Procesos por lotes.** Cada elemento va en su transacción: uno ocupado queda para la próxima vuelta sin deshacer los demás.

### Índices de las consultas diarias

PostgreSQL no crea índices para las claves foráneas. Estas consultas crecerían con la tienda y tienen el suyo: líneas y pagos de una venta, líneas de una devolución, ventas de un cliente, kárdex de un movimiento, códigos de barras de un producto, compras de una recepción y sesiones vigentes de una persona.

- **Cuándo agregar otro:** si una consulta de todos los días busca por una columna sin índice en una tabla que crece con las ventas. No hace falta en tablas de decenas de filas, y cada índice encarece registrar. `IndicesConsultasTest` comprueba con el plan de PostgreSQL que cada consulta use el suyo; ahí se agrega la nueva.
- **Al actualizar:** crear un índice detiene las escrituras de esa tabla mientras dura. Con 100 000 ventas tardó menos de medio segundo por empresa. Conviene actualizar fuera del horario de venta.

## Caja y fondo de guardado (módulo `CAJA`)

El módulo `CAJA` depende de `VENTAS` y está en los planes PRUEBA y PRO. Sus permisos son:

| Permiso | Permite |
|---|---|
| `CAJA:VER` | Ver cajas, sus propias sesiones y el fondo de guardado |
| `CAJA:OPERAR` | Abrir, registrar movimientos, separar al fondo, contar, cerrar, registrar entradas del fondo y sacar de él para gastos y mercadería |
| `CAJA:SUPERVISAR` | Ver, contar y cerrar las sesiones de otros usuarios y ver el efectivo esperado de una sesión abierta. Junto con `CAJA:OPERAR`: las demás salidas del fondo, el retiro del dueño desde la caja y pasar dinero del fondo a una caja |
| `CAJA:CONFIGURAR` | Crear y desactivar cajas, configurar la caja, crear o cerrar apartados y traspasar entre ellos |

Parámetros (por empresa o por sede, con `PUT /api/v1/cajas/configuracion`):

| Parámetro | Por defecto | Uso |
|---|---|---|
| `MODO_CAJA` | `POR_USUARIO` | `POR_USUARIO`: cada cajero opera su propia sesión. `COMPARTIDA`: las ventas de cualquier usuario van a la sesión abierta de la sede (o a la caja indicada con `cajaId`) |
| `CAJA_OBLIGATORIA` | `false` | Con `true`, una venta o anulación con efectivo exige una sesión abierta |
| `TOLERANCIA_CAJA` | `0.00` | Faltante máximo que se acepta sin justificación al cerrar en DETALLADO o AMBOS |

El cierre depende del modo de ventas de la sede:

- En DETALLADO o AMBOS se arquea el contado contra el esperado. El sobrante puede clasificarse como venta sin registro, que entra al resumen de ventas.
- En REPORTE_DIARIO las ventas en efectivo se calculan como contado − esperado (contado + egresos − fondo − ingresos que no son venta). Ese monto y lo declarado por otros medios alimentan el reporte diario del día.

**Arqueo a ciegas.** En DETALLADO o AMBOS, quien no tiene `CAJA:SUPERVISAR` cuenta sin saber cuánto debe haber:

- Una sesión abierta llega sin `esperado` ni el efectivo de `resumen.porMedioPago`, y `EFECTIVO_INSUFICIENTE` no dice cuánto hay.
- `POST /api/v1/cajas/sesiones/{id}/conteos` guarda lo contado, con el monto, el desglose o los dos, y recién entonces responde el esperado y la diferencia. Se puede contar otra vez. Los conteos no se editan ni se borran, y la sesión los muestra en orden. Mientras sigue abierta, cada quien ve solo los suyos; quien supervisa, todos.
- Para cerrar, el último conteo debe ser de quien cierra y tener el mismo monto y el efectivo esperado no debe haber cambiado. Si no, responde 422 `CONTEO_REQUERIDO`. Quien supervisa cierra sin contar antes.

En REPORTE_DIARIO no se oculta nada ni se cuenta antes: un conteo responde 422 `CONTEO_NO_APLICA`.

En los dos casos se puede guardar parte del contado en el fondo de guardado. Lo que queda se propone como fondo en la siguiente apertura.

Las categorías de egreso (`CATEGORIA_EGRESO_CAJA`) e ingreso (`CATEGORIA_INGRESO_CAJA`) son listas configurables. Cada una lleva en sus atributos una naturaleza fija:

| Naturaleza | Significado | Gasto del negocio |
|---|---|---|
| `GASTO` | Gastos menores y servicios | Sí |
| `GASTO_FINANCIERO` | Intereses de préstamos | Sí |
| `PAGO_PERSONAL` | Pago al personal (empleado opcional) | Sí |
| `ADELANTO_PERSONAL` | Adelanto al personal (empleado obligatorio; queda pendiente de descontar) | No |
| `COMPRA_MERCADERIA` | Pago de mercadería | No |
| `FINANCIAMIENTO` | Préstamos recibidos o pagados, aportes del dueño | No |
| `TRASLADO` | Dinero que se mueve sin gastarse: guardado, depósitos, reposición del fondo | No |
| `RETIRO_DUENO` | Lo que se lleva el dueño | No |

Las categorías de ingreso solo admiten `FINANCIAMIENTO` y `TRASLADO`. El medio de pago efectivo se reconoce por el atributo `{"efectivo": true}`.

**Por sede.** Quien no tiene acceso a todas las sedes trabaja solo con la caja de las suyas:

- Consultar una sesión de otra sede responde 404, aunque la persona sea su titular o supervise la caja. Editar una caja, abrirla, mover o separar dinero, pasarle dinero del fondo, contar o cerrar la sesión y cerrar un apartado responde 403 `SEDE_NO_PERMITIDA`.
- Un depósito no puede ir a la cuenta de otra sede, ni un pago o adelanto a un empleado de otra sede (403). Las cuentas sin sede sirven a todos.
- Cambiar la configuración de caja sin indicar `sedeId`, que vale para toda la empresa, exige acceso a todas las sedes. Vale también para `MODO_CAJA`, `CAJA_OBLIGATORIA` y `TOLERANCIA_CAJA` en `PUT /api/v1/parametros/{codigo}`.
- Si a un cajero le quitan la sede con la caja abierta, la cierra un supervisor de esa sede.

El fondo de guardado (`/api/v1/fondo-guardado`) tiene un saldo general y apartados con meta y fecha objetivo opcionales; cada apartado informa su avance y el aporte sugerido por día. Los depósitos exigen el banco y el número de operación.

- **Salidas:** con `CAJA:OPERAR` solo se saca para categorías de naturaleza `GASTO` o `COMPRA_MERCADERIA`. Las demás piden también `CAJA:SUPERVISAR`.
- **Del fondo a la caja:** `POST /api/v1/fondo-guardado/pases-a-caja` registra en una sola operación la salida del fondo y el ingreso en una sesión abierta de la misma sede. No cuenta como venta ni como gasto. Para deshacerlo se separa el mismo monto.

## Asistencia y planilla (módulos `PERSONAL` y `PLANILLA`)

La asistencia (`/api/v1/asistencia`) es parte de `PERSONAL`. Cada día de un empleado lleva una marca: `COMPLETO` (•), `MEDIO_DIA` (M), `DESCANSO` (D), `FALTA_JUSTIFICADA` o `FALTA_INJUSTIFICADA` (/). Los días fuera del vínculo (antes del ingreso o después del cese) se muestran como `FUERA_DE_VINCULO`. Así funciona:

- **Propuesta desde horarios:** las marcas se pueden proponer desde los horarios y nunca reemplazan las ya registradas.
- **Salida después del cambio de turno:** si alguien sale después del fin de su turno (o de `HORA_CAMBIO_TURNO` si no tiene turno), hay que decidir entre contar el día completo o pagar las horas extra.
- **Alertas:** se genera una alerta cuando hay 2 o más días seguidos con falta o sin marca. Los descansos no cortan la racha.
- **Días cerrados:** un día que pertenece a un periodo confirmado ya no se puede editar.

**Por sede.** Quien no tiene acceso a todas las sedes trabaja solo con el personal de las suyas:

- Leer por identificador un empleado, sus condiciones de pago, cargos, adelantos u horario, un periodo o su boleta responde 404 si es de otra sede.
- Cambiar cualquiera de ellos, su asistencia o sus pagos responde 403 `SEDE_NO_PERMITIDA` y no guarda nada. Mudar a un empleado exige acceso a la sede actual y a la nueva; al editarlo sin `sedeId`, se queda en la suya.
- Del personal de una sede inactiva se ocupa quien tiene acceso a todas las sedes: puede editarlo, cesarlo, liquidarlo y pagarle.
- Un periodo y sus pagos son de la sede que tenía el empleado al generarlo. El historial de pagos deja fuera los de sedes ajenas.
- Si el empleado se mudó, los periodos de su sede anterior muestran allí el total de sus cargos, sin el detalle. Si a un borrador le faltan días por marcar, los marca la sede nueva o quien tiene acceso a todas.
- Crear o editar un puesto, cambiar su sueldo base o crear un turno exige acceso a todas las sedes, porque valen para toda la empresa.

**Cese y acceso al sistema** (cambio `separar-cese-y-acceso`, parte de personal del #17). **Cambio incompatible:**
- Poner, cambiar o quitar el `usuarioId` de un empleado pide también `CONFIGURACION:USUARIOS`. Si falta, responde 403 `PERMISO_REQUERIDO` y no guarda nada. Si el usuario que se pone o se quita es una persona administradora, hay que serlo también (403 `SOLO_ADMINISTRADOR`). Guardar con el mismo `usuarioId` no lo pide. La edición reemplaza todos los datos: editar a un empleado vinculado sin enviar su `usuarioId` es quitarlo, y sin el permiso también responde 403.
- El cese se guarda siempre, pero quita el acceso, o cancela la invitación pendiente, solo si quien cesa podría hacerlo desde Usuarios: con `CONFIGURACION:USUARIOS` y, si la persona es administradora, siendo también administradora. Si no, el acceso no se toca. La protección de la única administradora (409 `ULTIMO_ADMINISTRADOR`) rige solo cuando el cese le quitaría el acceso.
- La respuesta del cese y la ficha del empleado (`GET /api/v1/personal/empleados/{id}`) traen `accesoPendiente`: verdadero mientras el usuario de un empleado cesado siga activo o invitado y no tenga otra ficha activa. Lo completa quien gestiona usuarios, desde Usuarios. La lista de empleados no lo trae.
- El acceso que quita un cese queda en la auditoría como `USUARIOS.USUARIO_DESACTIVADO`, y la invitación cancelada como `USUARIOS.INVITACION_CANCELADA`.

`PLANILLA` depende de `PERSONAL` y está en los planes que incluyen `PERSONAL`. Sus permisos son:

| Permiso | Permite |
|---|---|
| `PERSONAL:ASISTENCIA` | Registrar marcas, proponerlas desde los horarios y atender alertas |
| `PLANILLA:VER` | Consultar pagos por hacer, periodos, resumen, boleta e historial |
| `PLANILLA:GESTIONAR` | Generar, editar, recalcular, confirmar y anular periodos; generar liquidaciones |
| `PLANILLA:PAGAR` | Pagar periodos y anular pagos |

Cada empleado tiene condiciones de pago con vigencia (`/api/v1/personal/empleados/{id}/condiciones-pago`):
- **Modalidad:** `POR_DIA` (tarifas de día completo, medio día y hora extra) o `SUELDO_FIJO`.
- **Frecuencia:** `DIARIA`, `SEMANAL` con su día de pago, `QUINCENAL`, `MENSUAL` o `AL_TERMINO` (personal de apoyo que cobra con su liquidación).

El periodo semanal termina el día de pago. Por ejemplo, quien cobra los martes tiene periodos de miércoles a martes.

Cargos al personal:
- Los adelantos de la caja y las prendas que se lleva el personal quedan como cargos pendientes. Se descuentan en el siguiente pago, primero los más antiguos.
- El encargado puede reducir el descuento.
- Los egresos `PAGO_PERSONAL` de la caja cuentan como pagos a cuenta del periodo.

Los pagos salen de la caja, del fondo de guardado o de un medio externo, y aceptan `Idempotency-Key` de hasta 100 caracteres. Repetir la misma clave con el mismo origen y los mismos periodos devuelve el pago ya hecho, aunque después se haya anulado. La misma clave con otros periodos u otro origen responde 409 `CONFLICTO` y no paga nada. Si todos los netos eran 0.00 no se movió dinero ni queda guardada la clave: repetirla responde 409 porque el periodo ya está pagado.

Un pago se anula una sola vez, aunque lo pidan dos personas a la vez: la segunda recibe 409. Al anular un pago:
- si salió de la caja, se registra un ingreso de reversión en la caja;
- si salió del fondo, se registra una entrada en el fondo.

En ambos casos la reversión resta del gasto y de la naturaleza que deshace.

La **boleta interna** (`GET /api/v1/planillas/periodos/{id}/boleta`) es un comprobante interno del pago. No es la boleta de pago electrónica ni reemplaza a la planilla electrónica (PLAME). El régimen laboral y el sistema de pensión se registran como datos del empleado; el cálculo de aportes y retenciones queda para un cambio posterior.

En ventas:
- Una venta puede llevar `empleadoId` y `aplicarDescuentoPersonal`.
- El medio "Descuento por planilla" (`PLANILLA`) crea un cargo de consumo. Este medio no se acepta en los cobros ni en el reporte declarado.
- En modo REPORTE_DIARIO, los consumos se anotan con `POST /api/v1/ventas/consumos-personal` y se suman al reporte del día.

| Parámetro | Por defecto | Uso |
|---|---|---|
| `DESCUENTO_PERSONAL` | `0` | Porcentaje de descuento que se aplica a las compras del personal si se pide |
| `HORA_CAMBIO_TURNO` | `14:00` | Fin de turno que se usa cuando el empleado no tiene horario ese día |

## Compras (módulo `COMPRAS`)

El módulo `COMPRAS` depende de `INVENTARIO` y está en los planes PRUEBA y PRO. Sigue el flujo de la tienda: la lista de faltantes de la semana, el pedido al dueño o a un proveedor, la compra, la encomienda, el conteo del cuaderno y el visto bueno del dueño.

| Permiso | Permite |
|---|---|
| `COMPRAS:VER` | Ver proveedores, pedidos, compras, recepciones y cuentas por pagar |
| `COMPRAS:ANOTAR` | Anotar faltantes en la lista abierta y enviarla como pedido (cajera o encargado) |
| `COMPRAS:GESTIONAR` | Registrar proveedores y compras, marcar y cerrar pedidos, registrar y anular recepciones |
| `COMPRAS:RECIBIR` | Registrar la llegada, los gastos de la encomienda y el conteo |
| `COMPRAS:APROBAR` | Observar o aprobar el conteo (visto bueno del dueño) y vincular líneas a productos |
| `COMPRAS:PAGAR` | Registrar deuda inicial y abonos a proveedores, y anularlos |

Pagar desde el fondo de guardado también exige `CAJA:OPERAR`, y pagar desde una cuenta de dinero (origen `CUENTA`) exige `FINANZAS:OPERAR`; sin ellos responde 403 `PERMISO_REQUERIDO` sin guardar nada. Sin el módulo `CAJA` los orígenes `CAJA` y `FONDO` se rechazan con `CAJA_NO_DISPONIBLE`; el origen `EXTERNO` (dinero del dueño, transferencia) siempre está disponible.

| Parámetro | Por defecto | Uso |
|---|---|---|
| `WHATSAPP_PEDIDOS` | vacío | Número del dueño para el enlace `wa.me` del pedido (un celular de 9 dígitos recibe el prefijo 51). Vacío: WhatsApp deja elegir el contacto |
| `ENCABEZADO_PEDIDO` | `Pedido de mercadería` | Primera línea del mensaje del pedido |
| `PLAZO_CREDITO_PROVEEDOR` | `15` | Plazo de crédito que toma un proveedor nuevo si no se indica |
| `APROBACION_RECEPCION` | `true` | Con `false`, al terminar el conteo la recepción se aprueba sola |

Listas configurables: `TALLA` y `COLOR` (sembradas para los rubros ROPA y MULTIRUBRO), `TIPO_COMPROBANTE_COMPRA`, `AGENCIA_ENCOMIENDA` y `MOTIVO_NO_COMPRA`. Un ítem en uso no se borra, solo se desactiva. Las categorías de caja `ENCOMIENDA` y `PASAJES_MERCADERIA` son gastos; `PAGO_PROVEEDOR` es de sistema y la usan los abonos pagados desde la caja.

**Por sede.** Quien no tiene acceso a todas las sedes trabaja solo con las compras de las suyas:

- Consultar una compra, un pedido, una recepción, un abono o un adjunto de otra sede responde 404; cambiarlo responde 403 `SEDE_NO_PERMITIDA`, igual que repetir una `Idempotency-Key` usada en otra sede.
- Los proveedores son de toda la empresa, pero su deuda, su estado de cuenta y el historial de costos cuentan solo las sedes de la persona. Dos personas pueden ver deudas distintas del mismo proveedor.
- La deuda de un proveedor (`deuda`, en la lista, la ficha y las respuestas al registrar, editar o cambiar su estado) solo llega a quien tiene `COMPRAS:VER` o `COMPRAS:PAGAR`, los permisos de las cuentas por pagar. Para los demás el campo **falta**: no llega en cero. Quien solo anota faltantes o solo gestiona proveedores sigue buscándolos con sus demás datos. **Cambio incompatible** (`ocultar-deuda-de-proveedores`, #43): un rol con `COMPRAS:GESTIONAR` y sin `COMPRAS:VER` deja de ver la deuda; se le devuelve con `COMPRAS:VER`.
- Una compra o un abono no se paga desde la cuenta de dinero de una sede a la que la persona no tiene acceso (403). Las cuentas sin sede sirven a todos. Un gasto de recepción tampoco va a nombre de un empleado de una sede sin acceso, ni de uno cesado.

**Lista de faltantes y pedidos** (`/api/v1/compras/listas/{sedeId}` y `/api/v1/compras/pedidos`):

- Cada sede tiene una lista abierta. Cada línea lleva una descripción libre, y opcionalmente cantidad, tallas, colores, precio de referencia, producto y proveedor sugerido.
- Las sugerencias proponen los productos bajo su stock mínimo en los almacenes de la sede.
- Al enviar, la lista se convierte en el pedido `P-0001`, `P-0002`… y la sede recibe una lista nueva. `GET /pedidos/{id}/mensaje` devuelve el texto y el enlace de WhatsApp; `GET /pedidos/{id}/resumen` devuelve el avance agrupado por estado.
- El dueño marca cada línea `COMPRADO` (con cantidad y costo opcionales), `NO_COMPRADO` (con motivo) o `PENDIENTE`. Al cerrar el pedido, cada línea que no se compró completa se traslada a la lista abierta o se desiste con motivo.
- Las líneas trasladadas conservan su historia: `GET /pedidos/lineas/{id}/trazabilidad`, `GET /listas/{sedeId}/recurrentes` y `GET /pedidos/desistidos`.

**Compras** (`/api/v1/compras`, acepta `Idempotency-Key`):

- El costo de cada línea es el que se pagó, con IGV incluido. Una compra puede ligarse a su pedido de origen: lo comprado se suma a cada línea del pedido.
- Los pagos pueden salir de la caja (egreso `COMPRA_MERCADERIA`), del fondo o de un medio externo. Lo que no se paga queda como deuda con el proveedor, con vencimiento según su plazo.
- Una compra se anula solo si su mercadería no entró al stock y no tiene abonos vigentes. La anulación revierte los pagos.
- Los adjuntos (`/api/v1/compras/pedidos/{pedidoId}/adjuntos`, `/api/v1/compras/recepciones/{recepcionId}/adjuntos` y `/api/v1/compras/{compraId}/adjuntos`) aceptan JPG, PNG, WEBP o PDF de hasta 5 MB, validados por sus bytes, y como máximo 10 por documento.
- `GET /api/v1/proveedores/costos?productoId=` compara el último costo de cada proveedor.

**Recepción de mercadería** (`/api/v1/compras/recepciones`):

1. Se registra una `ENCOMIENDA` (agencia, guía, bultos, entrega en `TIENDA` o `TERMINAL`) o una `ENTREGA_DIRECTA`, con lo que se espera: compras, las líneas compradas de un pedido o líneas escritas a mano.
   Una encomienda puede llevar `llegadaEsperada`, la fecha en que se espera en la tienda. Es opcional, no puede ser anterior a la fecha de la recepción (400) y una entrega directa no la lleva. `PUT /api/v1/compras/recepciones/{id}/llegada-esperada {llegadaEsperada}` (`COMPRAS:GESTIONAR` o `COMPRAS:RECIBIR`, en una sede con acceso) la cambia o la quita (`null`) mientras la recepción esté en camino o en el terminal; después responde 409. El cambio queda en el historial como `LLEGADA_ESPERADA`. Sin fecha, la recepción no sale en la agenda ni como tarea hasta llegar al terminal. Migración de empresa `V1_83`.
2. La llegada pasa por `EN_TERMINAL` cuando la encomienda llega al terminal y termina en `RECIBIDA`, con los bultos que llegaron. Los gastos (flete, pasajes) se pagan desde la caja o por fuera y suman al costo de la recepción.
3. El conteo se escribe por partes, como en el cuaderno (`12+14`, `8+5+5`), y admite líneas que llegaron sin esperarse. **Conteo a ciegas:** quien no tiene `COMPRAS:APROBAR` ni `COMPRAS:GESTIONAR` no ve las cantidades esperadas, la comparación ni los costos hasta terminar el conteo.
4. Al terminar el conteo, la recepción queda `POR_APROBAR`. El dueño la observa con una nota (vuelve a `RECIBIDA`) o la aprueba. Al aprobar, lo contado de las líneas con producto entra al stock como ingreso `COMPRA`, una sola vez, con el costo de la compra o el costo vigente del producto. Los faltantes elegidos pasan a la lista abierta.

**Cuentas por pagar** (`/api/v1/cuentas-por-pagar`):

- Además de las compras a crédito, se puede registrar la deuda que ya existía antes del sistema (`/deudas-iniciales`).
- Los abonos (aceptan `Idempotency-Key`) se aplican a los documentos elegidos o a los que vencen primero, y nunca superan la deuda. Anular un abono devuelve los saldos y revierte el dinero.
- También ofrece el estado de cuenta por proveedor, la antigüedad por tramos y los documentos por vencer en los próximos días.

## Cuentas de dinero y préstamos (módulo `FINANZAS`)

El módulo `FINANZAS` depende de `VENTAS` y está en los planes PRUEBA y PRO. Lleva el dinero que no está en la caja ni en el fondo (bancos, Yape, el POS de tarjetas) y los préstamos recibidos u otorgados.

| Permiso | Permite |
|---|---|
| `FINANZAS:VER` | Ver cuentas, movimientos, posición de dinero, préstamos, vencimientos e intereses |
| `FINANZAS:OPERAR` | Registrar movimientos manuales, traslados entre cuentas, retiros a la caja y confirmar abonos de tarjeta |
| `FINANZAS:GESTIONAR` | Registrar, editar y desactivar cuentas, asociar medios de pago, ajustar al extracto, anular movimientos y todo lo de préstamos |

Lista nueva: `ENTIDAD_FINANCIERA` (BCP, BBVA, Interbank, Scotiabank, Banco de la Nación, Mibanco, cajas municipales, Yape, Plin, Niubiz, Izipay y Otra). Categorías nuevas de caja: `PRESTAMO_OTORGADO` y `COBRO_PRESTAMO` (FINANCIAMIENTO), `COMISION_TARJETA` (GASTO_FINANCIERO, de sistema), `INTERES_COBRADO` (INGRESO_FINANCIERO, una naturaleza solo de ingreso) y `RETIRO_BANCO` (TRASLADO, de sistema). `DEPOSITO_BANCO` lleva el atributo `deposito`.

**Por sede.** Vale para cuentas, préstamos, gastos fijos y alquileres. Quien no tiene acceso a todas las sedes trabaja solo con lo de las suyas y con lo que no tiene sede:

- Consultar algo de otra sede responde 404; cambiarlo o mover su dinero responde 403 `SEDE_NO_PERMITIDA`, igual que repetir una `Idempotency-Key` usada en otra sede. Listas, totales, vencimientos e intereses cuentan solo sus sedes.
- Ningún pago, cobro, traslado, retiro ni desembolso usa la cuenta de una sede a la que la persona no tiene acceso. Anular un pago devuelve el dinero a la cuenta de donde salió.
- Lo que no tiene sede vale para toda la empresa. Crear, editar o desactivar una cuenta o un gasto fijo así, ponerle o quitarle la sede, y asociar un medio de pago sin `sedeId` exige acceso a todas las sedes. Usarlo (pagar ese gasto, mover dinero de esa cuenta) pide solo el permiso de finanzas.
- Desactivar una cuenta le quita sus medios de pago. Si alguno es de toda la empresa, exige acceso a todas las sedes; si es de otra sede, acceso a esa sede.
- Un préstamo muestra el monto que asigna a una compra de otra sede, pero no su fecha, total ni proveedor. Una compra no muestra los préstamos de otra sede.

**Cuentas** (`/api/v1/cuentas-dinero`):

- Tipos `BANCO`, `BILLETERA`, `TARJETA` y `OTRA`, todas en soles, con saldo inicial a una fecha. Una cuenta `TARJETA` indica su comisión (%), sus días de abono y la cuenta `BANCO` donde abona. Solo se desactiva con saldo y monto por liquidar en cero (`CUENTA_CON_SALDO`).
- `PUT /medios` asocia un medio de pago (Yape, Plin, Transferencia, Tarjeta…) a una cuenta para la empresa o para una sede; la de la sede manda. Efectivo, a cuenta y planilla no se asocian. `GET /medios/sin-cuenta?sedeId=` lista los que faltan.
- Con el módulo activo, cada pago de una venta o de un cobro con un medio asociado entra a su cuenta, y la anulación lo revierte en la misma cuenta. Si la cuenta se desactiva justo entonces, la venta se registra como si el medio no tuviera cuenta. Si la venta tuvo devoluciones reembolsadas en efectivo, cada cuenta revierte solo lo que queda de su medio, con el mismo reparto que la caja (primero el efectivo, luego los demás medios en el orden de los pagos). El ingreso original queda marcado como revertido aunque la reversión sea menor. Las anulaciones anteriores a este comportamiento no se corrigen solas: se ajustan con el ajuste al saldo del extracto. El reporte diario aporta su monto por medio y, al corregirse o recibir un cierre de caja, solo la diferencia.
- Un egreso de caja o una salida del fondo con la categoría `DEPOSITO_BANCO` pide `cuentaId` y sube esa cuenta. `POST /retiros` lleva dinero de una cuenta a la sesión abierta como ingreso `RETIRO_BANCO`.
- `POST /{id}/movimientos` registra ingresos y egresos manuales con una categoría de caja, `POST /traslados` mueve dinero entre cuentas y `POST /{id}/ajustes` cuadra el saldo con el extracto a una fecha (nota obligatoria). Ningún egreso supera el saldo (`SALDO_CUENTA_INSUFICIENTE`).
- `GET /{id}/movimientos?desde&hasta` devuelve saldo inicial, saldo acumulado por movimiento y resumen por naturaleza. `GET /posicion?sedeId=` suma el efectivo esperado de las cajas abiertas, el fondo, las cuentas y lo que falta liquidar de las tarjetas.

**Liquidación de tarjeta.** Lo cobrado con un medio asociado a una cuenta `TARJETA` queda por liquidar, agrupado por fecha de venta. `GET /liquidaciones` propone el abono neto (bruto menos la comisión) y su fecha esperada, y marca los vencidos. `POST /liquidaciones/{id}/confirmacion` registra lo recibido: el POS baja en el bruto, la cuenta de abono sube en lo recibido y la diferencia queda como comisión (GASTO_FINANCIERO).

**Operaciones a la vez.** Quien mueve dinero de una cuenta, confirma un abono o cambia un préstamo espera a la operación anterior y vuelve a leer los datos antes de cambiarlos. El saldo suma todos los cobros aunque lleguen juntos. Confirmar un abono, anular un movimiento manual o anular un pago de préstamo se aplica una sola vez; la segunda petición recibe un 409.

Antes de `cuadrar-finanzas-simultaneas` no era así y alguna cuenta pudo quedar descuadrada. Estas consultas solo leen y se ejecutan en la base de cada empresa. La primera lista las cuentas cuyo saldo no coincide con sus movimientos:

```sql
SELECT c.id, c.nombre, c.saldo + c.por_liquidar AS guardado,
       coalesce(sum(CASE m.tipo WHEN 'INGRESO' THEN m.monto ELSE -m.monto END), 0) AS segun_movimientos
  FROM cuenta_dinero c LEFT JOIN cuenta_movimiento m ON m.cuenta_id = c.id
 GROUP BY c.id
HAVING c.saldo + c.por_liquidar
       <> coalesce(sum(CASE m.tipo WHEN 'INGRESO' THEN m.monto ELSE -m.monto END), 0);
```

El ajuste al extracto **no** corrige estas cuentas: compara el extracto con los movimientos, que están completos, y no encuentra diferencia. Una vez revisada la cuenta, quien administra la base iguala el saldo a sus movimientos:

```sql
BEGIN;
SELECT saldo, por_liquidar FROM cuenta_dinero WHERE id = '<cuenta>' FOR UPDATE;
UPDATE cuenta_dinero c
   SET saldo = CASE WHEN c.tipo = 'TARJETA' THEN c.saldo ELSE t.total END,
       por_liquidar = CASE WHEN c.tipo = 'TARJETA' THEN t.total ELSE c.por_liquidar END
  FROM (SELECT coalesce(sum(CASE tipo WHEN 'INGRESO' THEN monto ELSE -monto END), 0) AS total
          FROM cuenta_movimiento WHERE cuenta_id = '<cuenta>') t
 WHERE c.id = '<cuenta>';
COMMIT;
```

La segunda lista lo que se anuló o confirmó dos veces, si el dinero pasó por una cuenta. En las cuentas de tipo `BANCO`, `BILLETERA` y `OTRA` el ajuste al extracto quita lo que sobra. Una cuenta `TARJETA` no admite ajuste: si un abono se confirmó dos veces, le queda menos por liquidar de lo que debe y su comisión cuenta dos veces como gasto. Hay que revisarla a mano.

```sql
SELECT c.nombre, 'anulado dos veces' AS caso, m.revierte_id AS id
  FROM cuenta_movimiento m JOIN cuenta_dinero c ON c.id = m.cuenta_id
 WHERE m.revierte_id IS NOT NULL GROUP BY c.nombre, m.revierte_id HAVING count(*) > 1
UNION ALL
SELECT c.nombre, 'abono confirmado dos veces', m.liquidacion_id
  FROM cuenta_movimiento m JOIN cuenta_dinero c ON c.id = m.cuenta_id
 WHERE m.origen = 'LIQUIDACION_TARJETA' AND m.tipo = 'INGRESO'
 GROUP BY c.nombre, m.liquidacion_id HAVING count(*) > 1;
```

La tercera lista las cuentas de tarjeta con dinero por liquidar que no está en ningún grupo pendiente. Pasaba si una venta entraba mientras se confirmaba el abono de ese día, o si el abono se confirmó dos veces:

```sql
SELECT c.id, c.nombre, c.por_liquidar, coalesce(sum(l.bruto), 0) AS en_grupos
  FROM cuenta_dinero c
  LEFT JOIN liquidacion_tarjeta l ON l.cuenta_id = c.id AND l.estado = 'PENDIENTE'
 WHERE c.tipo = 'TARJETA'
 GROUP BY c.id HAVING c.por_liquidar <> coalesce(sum(l.bruto), 0);
```

La cuarta lista los préstamos cuya deuda no coincide con sus pagos, como pasaba al anular dos veces el mismo pago. Ajustar la cuenta no corrige la deuda ni las cuotas: también hay que revisarlos a mano.

```sql
SELECT p.numero, p.contraparte, p.capital_pendiente,
       p.capital - coalesce(sum(x.capital), 0) AS segun_pagos
  FROM prestamo p
  LEFT JOIN prestamo_pago x ON x.prestamo_id = p.id AND x.estado = 'VIGENTE'
 GROUP BY p.id HAVING p.capital_pendiente <> p.capital - coalesce(sum(x.capital), 0);
```

**Préstamos** (`/api/v1/prestamos`, registro y pagos aceptan `Idempotency-Key`):

| Modalidad | Ejemplo |
|---|---|
| `INTERES_MENSUAL` | La Sra. Lucy presta 5000.00 a 100.00 por mes (`interesTipo` `MONTO`) o al 5 % del capital pendiente (`PORCENTAJE`). El interés no descuenta el capital. Al devolver todo el capital se elige el interés del mes en curso: `COMPLETO`, `PROPORCIONAL` (por días: devolver el día 15 de un mes de 31 días cuesta 48.39) o `SIN_INTERES` |
| `MONTO_FIJO` | Un prestamista da 1000.00 a devolver 1200.00 en 10 cuotas semanales de 120.00 (`DIARIA` puede saltar domingos, también `QUINCENAL` y `MENSUAL`) |
| `CRONOGRAMA` | Se copian las cuotas que entrega la caja o el banco (capital, interés y otros cargos); el capital debe sumar el préstamo (`CRONOGRAMA_NO_CUADRA`) |
| `CUOTA_FIJA` | 10000.00 a una TEM de 2 % (o una TEA) en 12 cuotas de 945.60; `POST /simulacion` calcula el cronograma sin registrar nada |

- El desembolso y cada pago o cobro van a la caja, al fondo, a una cuenta o son `EXTERNO`. El interés y los cargos pagados son GASTO_FINANCIERO, el interés cobrado es INGRESO_FINANCIERO y el capital es FINANCIAMIENTO: nada de eso es venta ni gasto del negocio.
- Los pagos de cuotas se aplican a la cuota más antigua: cargos, interés y capital, y nunca superan lo pendiente (`PAGO_EXCEDE_DEUDA`). `POST /pagos/{id}/anulacion` devuelve los saldos y revierte el dinero.
- `POST /{id}/condonaciones` perdona interés con nota, `POST /{id}/reprogramacion` reemplaza las cuotas sin pagos, `PUT /{id}/interes` cambia el interés mensual desde el período siguiente y `POST /{id}/anulacion` anula un préstamo sin pagos revirtiendo el desembolso.
- **Uso en compras:** `POST /{id}/compras` vincula un préstamo recibido a las compras que financió, sin superar su capital (`ASIGNACION_EXCEDE_CAPITAL`). El detalle de la compra muestra sus préstamos y una compra anulada deja de contar.
- `GET /vencimientos?dias=7` lista las cuotas y períodos por vencer y vencidos; `GET /intereses?desde&hasta` resume el interés pagado y cobrado por préstamo.

Las compras y los abonos a proveedores también pueden pagarse con origen `CUENTA` y `cuentaId`: salen de la cuenta como COMPRA_MERCADERIA y su anulación lo revierte. Sin el módulo se rechazan con `FINANZAS_NO_DISPONIBLE`. **Cambio incompatible** (`exigir-finanzas-al-pagar-desde-cuenta`, #44): registrarlas exige además `FINANZAS:OPERAR`. Sin él responde 403 `PERMISO_REQUERIDO`, aunque un solo pago de la compra salga de la cuenta, y no se guarda nada. Anularlas no lo pide. Quien hoy paga desde una cuenta solo con permisos de compras necesita que se le dé ese permiso, que también deja registrar movimientos manuales, traslados entre cuentas y retiros; mientras tanto puede registrar la compra a crédito.

## Gastos fijos y alquileres (módulo `FINANZAS`)

Usan los mismos permisos de `FINANZAS`: `VER` consulta, `OPERAR` registra recibos, pagos, cobros, cargos y garantías, y `GESTIONAR` registra y edita gastos y contratos, omite obligaciones, ajusta rentas, condona mora, anula y finaliza. Todo pago o cobro elige su origen: `CAJA` (`cajaId`), `FONDO` (`apartadoId`, pide también `CAJA:OPERAR`), `CUENTA` (`cuentaId`) o `EXTERNO`.

Naturaleza nueva de caja: `OTRO_INGRESO`, solo de ingreso, que no es venta. En el modo `REPORTE_DIARIO` el cierre la descuenta al calcular las ventas en efectivo. Categorías nuevas:

| Categoría | Tipo | Naturaleza | Sistema |
|---|---|---|---|
| `ALQUILER` | Egreso | GASTO | No |
| `GARANTIA_ENTREGADA`, `DEVOLUCION_GARANTIA` | Egreso | FINANCIAMIENTO | Sí |
| `ALQUILER_COBRADO` | Ingreso | OTRO_INGRESO | No |
| `REEMBOLSO_SERVICIOS`, `MORA_COBRADA`, `DANOS_COBRADOS` | Ingreso | OTRO_INGRESO | Sí |
| `GARANTIA_RECIBIDA`, `GARANTIA_RECUPERADA` | Ingreso | FINANCIAMIENTO | Sí |
| `DEVOLUCION_ALQUILER` | Egreso | GASTO | Sí |
| `ALQUILER_DEVUELTO` | Ingreso | OTRO_INGRESO | Sí |

**Gastos fijos** (`/api/v1/gastos-fijos`, los pagos aceptan `Idempotency-Key`):

- Un gasto tiene nombre, categoría de egreso, frecuencia (`MENSUAL`, `BIMESTRAL`, `TRIMESTRAL`, `SEMESTRAL`, `ANUAL`), día de vencimiento (31 se ajusta al fin de mes), `mesInicio` y `mesFin` opcional, y proveedor o suministro opcionales. La `forma` decide el monto de cada período: `FIJO` con `monto`, o `RECIBO` con `estimado` opcional, donde el monto real llega con el recibo.
- Las obligaciones se generan solas hasta el período en curso. `PUT /obligaciones/{id}/recibo` registra el monto real, el número y el vencimiento del recibo, y se corrige mientras no tenga pagos. `POST /obligaciones/{id}/omision` y `/reapertura` sacan o devuelven un período sin pagos.
- `POST /obligaciones/{id}/pagos` paga en una o varias partes, sin superar lo pendiente (`PAGO_EXCEDE_DEUDA`). Un recibo sin monto no se paga (`RECIBO_PENDIENTE`). El dinero sale con la categoría del gasto y `POST /pagos/{id}/anulacion` lo revierte.
- `GET /vencimientos?dias=7` lista lo vencido y lo que vence pronto, incluidos los recibos que se esperan. `GET /resumen?desde=2027-01&hasta=2027-03` compara estimado, real, pagado y pendiente por categoría y gasto.

**Alquileres** (`/api/v1/alquileres`, registro y cobros aceptan `Idempotency-Key`):

- Un contrato `COBRADO` alquila un espacio de la tienda a un inquilino. Un contrato `PAGADO` es el alquiler del local. Los dos llevan contraparte, espacio, inicio, fin opcional, día de pago (1 a 31) y renta, y se numeran AL-0001. Un COBRADO puede indicar `contratoLocalId`: el PAGADO vigente del local que subarrienda. El alquiler del local también puede llevarse como un gasto fijo de categoría `ALQUILER`.
- Las cuotas son mensuales, con la renta vigente del mes. Si el contrato empieza después del día de pago, la primera vence el día de inicio. `PUT /{id}/renta` cambia la renta desde un mes sin pagos y guarda el historial.
- `PUT /{id}/servicios` reparte gastos fijos al inquilino por `MONTO` o `PORCENTAJE`. Cada recibo o período FIJO agrega un cargo a la cuota del mes de su vencimiento, y el cargo se recalcula mientras no tenga pagos. `POST /cuotas/{id}/cargos` agrega cargos a mano. En un PAGADO el cargo lleva su categoría de egreso (`SERVICIOS` por defecto). `DELETE /cargos/{id}` quita un cargo sin pagos.
- Mora `FIJA` o `POR_DIA` con días de gracia: corre desde el día siguiente al vencimiento más la gracia y queda fija cuando la cuota se salda. Al anular ese cobro vuelve a correr. `POST /{id}/condonaciones` la perdona total o parcialmente con nota.
- `POST /{id}/pagos` aplica a la cuota más antigua en este orden: mora, cargos y renta. En un COBRADO entran `ALQUILER_COBRADO`, `REEMBOLSO_SERVICIOS` y `MORA_COBRADA`, un movimiento por categoría. En un PAGADO salen `ALQUILER` (renta y mora) y la categoría de cada cargo. `POST /pagos/{id}/anulacion` revierte cada movimiento. Un cobro o pago aplicado a la renta de un mes con renta pagada de más responde 409, porque esa renta ya se devolvió o se usó al finalizar.
- `POST /{id}/garantia` registra la garantía recibida (COBRADO) o entregada (PAGADO) como FINANCIAMIENTO. `POST /{id}/finalizacion` cierra el contrato en una transacción. Quita las cuotas posteriores sin pagos y liquida la garantía en este orden:
  1. Cubre la deuda como un cobro o pago compensado, que no cambia el saldo del origen.
  2. Descuenta los daños indicados en `danos`, también compensados (COBRADO: `DANOS_COBRADOS`; PAGADO: `ALQUILER`).
  3. Devuelve o recupera el resto.

  En la caja se registra primero lo que entra. Si el resto no alcanza, se rechaza con `EFECTIVO_INSUFICIENTE`. La deuda que la garantía no cubre sigue pendiente.

  **Último mes** (cambio `cobrar-ultimo-mes-alquiler`, #29). `ultimoMes` es `COMPLETO` (por defecto, como antes) o `PROPORCIONAL`; otro valor da 400. Por días, la fecha de fin no puede ser futura (400 en `fin`).
  - Por días, la renta del mes de fin es `renta × días usados ÷ días del mes`, a dos decimales con la mitad hacia arriba. Los días van del primero del mes, o del inicio del contrato si cae en ese mes, hasta el fin, los dos incluidos. Ejemplo: 600.00 hasta el 14 de febrero de un año de 28 días da 300.00.
  - Un mes posterior que se quedó por tener pagos queda con renta 0. Los cargos y la mora ya generada siguen completos; si la cuota ya no debe renta ni cargos, su mora queda fija.
  - Lo pagado de más pasa a `rentaDevuelta` de su cuota, y `rentaCompleta` guarda la renta anterior. El historial guarda un evento `ULTIMO_MES` por cuota ("2027-02: 14 de 28 días, de 600.00 a 300.00; pagado de más 300.00").
  - La renta pagada de más se usa después de la garantía: cubre la deuda con un cobro o pago compensado (referencia "Renta pagada de más", que no se anula), luego los daños que la garantía no alcanzó, y el resto se devuelve. Va aparte de la garantía: en un COBRADO sale como `DEVOLUCION_ALQUILER` (GASTO) y en un PAGADO entra como `ALQUILER_DEVUELTO` (OTRO_INGRESO), con la referencia al contrato. También vale para un contrato sin garantía, y pide `origen`.
  - Si los daños superan lo que queda de las dos fuentes, 400 en `danos`. Todo va en una transacción: si falta efectivo, no cambia nada.
- `POST /{id}/anulacion` anula un contrato sin cobros ni garantía (`CONTRATO_CON_MOVIMIENTOS`). `GET /?direccion&estado&contraparte` lista los contratos con su deuda, lo vencido y el próximo vencimiento. `GET /{id}` muestra cuotas, cobros, garantía, servicios, rentas e historial. `GET /vencimientos?dias=7` incluye cobrados y pagados. `GET /{id}/neto?desde&hasta` compara la renta y los cargos del local con los de sus subarriendos, mes a mes.

**Gastos fijos y alquileres a la vez.** Todas sus operaciones, también las consultas, pasan de una en una dentro de cada empresa: se cruzan entre sí, porque un recibo se reparte entre contratos y cobrar un contrato cambia lo repartido. La segunda espera y parte de lo que dejó la primera. Una operación nueva debe pedir el turno (`SoporteFinanzas.tomarTurno`) antes de leer nada; `GastosYAlquileresSimultaneosTest` lo revisa.

Antes de `no-perder-pagos-de-gastos-y-alquileres` un pago podía perderse. Estas consultas solo leen y se ejecutan en la base de cada empresa. La primera lista las obligaciones cuyo pagado no coincide con sus pagos vigentes:

```sql
SELECT g.nombre, o.periodo_inicio, o.pagado, coalesce(sum(p.monto), 0) AS segun_pagos
  FROM gasto_obligacion o
  JOIN gasto_fijo g ON g.id = o.gasto_id
  LEFT JOIN gasto_pago p ON p.obligacion_id = o.id AND p.estado = 'VIGENTE'
 GROUP BY g.nombre, o.id HAVING o.pagado <> coalesce(sum(p.monto), 0);
```

La segunda lista las cuotas y los cargos de alquiler cuyo pagado no coincide con lo que aplicaron sus cobros vigentes:

```sql
WITH aplicado AS (
  SELECT a.cuota_id, a.cargo_id, a.concepto, a.monto
    FROM alquiler_aplicacion a JOIN alquiler_pago p ON p.id = a.pago_id AND p.estado = 'VIGENTE'
), partes AS (
  SELECT q.contrato_id, q.mes, 'RENTA' AS parte, q.pagado_renta AS pagado,
         (SELECT coalesce(sum(monto), 0) FROM aplicado WHERE cuota_id = q.id AND concepto = 'RENTA') AS segun_cobros
    FROM alquiler_cuota q
  UNION ALL
  SELECT q.contrato_id, q.mes, 'MORA', q.pagado_mora,
         (SELECT coalesce(sum(monto), 0) FROM aplicado WHERE cuota_id = q.id AND concepto = 'MORA')
    FROM alquiler_cuota q
  UNION ALL
  SELECT x.contrato_id, q.mes, x.concepto, x.pagado,
         (SELECT coalesce(sum(monto), 0) FROM aplicado WHERE cargo_id = x.id)
    FROM alquiler_cargo x JOIN alquiler_cuota q ON q.id = x.cuota_id
)
SELECT c.numero, c.contraparte, t.mes, t.parte, t.pagado, t.segun_cobros
  FROM partes t JOIN alquiler_contrato c ON c.id = t.contrato_id
 WHERE t.pagado <> t.segun_cobros ORDER BY c.numero, t.mes;
```

Lo que aparezca se revisa a mano, en este orden:

1. **No anule el pago que falta**, porque el pagado quedaría en negativo. Si después se cobró o pagó otra vez, anule solo el repetido. Uno hecho con la garantía al finalizar el contrato no se puede anular.
2. Quien administra la base iguala el pagado a la última columna de la consulta, con un respaldo previo.

Las consultas no encuentran un recibo que se corrigió mientras se cobraba su parte: ahí el cargo quedó con el monto anterior, sin que se perdiera ningún pago.

## Notificaciones y tributos (módulo `NOTIFICACIONES`)

El módulo viene en los planes PRUEBA y PRO y no depende de otros. Sus permisos son `NOTIFICACIONES:VER` (bandeja, preferencias y envíos propios), `NOTIFICACIONES:TRIBUTOS` (calendario y marcas de declaración) y `NOTIFICACIONES:GESTIONAR` (perfil tributario, anticipación, hora del resumen, deshacer marcas y envíos de toda la empresa). Con el módulo inactivo, todo responde 403 y la empresa no recibe resúmenes.

**Cronograma de SUNAT** (operadores, `/api/v1/plataforma/cronograma-tributario`). Es uno para toda la plataforma. Cada período trae once fechas: una por último dígito del RUC (`0` a `9`) y una para buenos contribuyentes (`BC`), todas después del cierre del período.

- `PUT /{tipo}/periodos/{periodo}` registra o reemplaza un período `MENSUAL` (`2027-01`) o `ANUAL` (`2026`) con `{"fechas": {"0": "2027-02-12", …, "9": "2027-02-25", "BC": "2027-02-26"}}`. Cada fecha que cambia queda en el historial del período.
- `POST /importacion` recibe un CSV (`Content-Type: text/csv`) con una fila por período. Valida todas las filas y registra todo o nada; si hay errores, responde 400 con `errores: [{fila, mensaje}]`.

  ```csv
  tipo,periodo,d0,d1,d2,d3,d4,d5,d6,d7,d8,d9,bc
  MENSUAL,2027-01,2027-02-12,2027-02-13,2027-02-14,2027-02-15,2027-02-16,2027-02-19,2027-02-20,2027-02-21,2027-02-22,2027-02-25,2027-02-26
  ANUAL,2026,2027-03-22,2027-03-23,2027-03-24,2027-03-25,2027-03-26,2027-03-29,2027-03-30,2027-03-31,2027-04-01,2027-04-05,2027-04-06
  ```
- `GET ?anio=2027` lista los períodos del año con sus fechas y cambios. `GET /pendientes?fecha=` lista los períodos sin cronograma hasta dos meses después (por defecto, hoy).

**Tributos de la empresa** (`/api/v1/tributos`):

- `PUT /perfil` (GESTIONAR) registra `{"regimen": "RMT", "desde": "2027-01", "buenContribuyente": false, "plame": true}`. Los regímenes son `NRUS`, `RER`, `RMT` y `GENERAL`, y un RUC 20 no puede estar en el NRUS. Cada régimen rige desde su período y el anterior queda en el historial. No se puede empezar un régimen en un período igual o anterior al último con una declaración marcada (409).
- `GET /calendario?anio&obligacion&estado` (TRIBUTOS) calcula las obligaciones al leer: `CUOTA_NRUS` o `IGV_RENTA` cada mes, `PLAME` si la empresa la declara, y `RENTA_ANUAL` si el régimen de diciembre es RMT o GENERAL. El vencimiento sale del grupo de la empresa: último dígito del RUC, o `BC`. Los estados son `PENDIENTE`, `VENCIDA`, `PRESENTADA` y `SIN_CRONOGRAMA` (un período cerrado cuyo cronograma no se cargó). Sin perfil responde 422 `PERFIL_TRIBUTARIO_FALTANTE`. El calendario no pasa de diciembre del año siguiente.
- `POST /declaraciones` (TRIBUTOS) marca una obligación como presentada con `{obligacion, periodo, fecha, numeroOrden, nota}`. La fecha no puede ser futura, y si es posterior al vencimiento la obligación se ve `fueraDePlazo`. `POST /declaraciones/{id}/anulacion` (GESTIONAR) la deshace con `motivo` y la deja en el historial de la obligación.

**Bandeja de avisos** (`/api/v1/avisos`). Reúne lo pendiente con fecha de cada fuente cuyo módulo está activo. Cada usuario ve solo las fuentes que permiten sus permisos:

| Fuente | Origen | Permiso |
|---|---|---|
| `GASTO_FIJO` | Obligaciones con saldo y recibos esperados | `FINANZAS:VER` |
| `ALQUILER` | Cuotas con saldo (renta, cargos y mora), cobradas y pagadas | `FINANZAS:VER` |
| `PRESTAMO` | Cuotas con saldo, recibidos y otorgados | `FINANZAS:VER` |
| `CUENTA_POR_PAGAR` | Documentos de proveedores con saldo | `COMPRAS:VER` o `COMPRAS:PAGAR` |
| `CUENTA_POR_COBRAR` | Créditos de clientes con saldo y vencimiento | `VENTAS:CUENTAS` o `VENTAS:COBRAR` |
| `TRIBUTO` | Obligaciones PENDIENTES o VENCIDAS | `NOTIFICACIONES:TRIBUTOS` |

- `GET ?fuente=` sincroniza los avisos con el estado actual de cada origen. Muestra lo vencido primero y luego por vencimiento, con `noLeidos` y `totales` por fuente (cantidad, vencidos y monto). Un aviso aparece desde los días de anticipación de su fuente antes del vencimiento. Por defecto son 3 días, y 5 para `TRIBUTO`.
- `GET /cantidad-no-leidos`, `POST /lectura` (`{"ids": […]}` o `{"todos": true}`) y `POST /{id}/descarte`. Leído y descartado son de cada usuario. Si cambia el monto o el vencimiento del origen, el aviso vuelve como nuevo. Un aviso con responsable lo ven solo esa persona y quien supervisa su fuente (hoy, solo los de tickets). Descartar un aviso que no se puede ver responde 404.
- `GET`/`PUT /configuracion` (GESTIONAR): `{"horaResumen": "07:00", "anticipacion": {"ALQUILER": 5, "TRIBUTO": 7}}`, de 0 a 30 días.

**Resumen diario.**

- `GET`/`PUT /api/v1/avisos/preferencias` activa `correo` (al correo de acceso) y `whatsapp`. Los dos empiezan desactivados. WhatsApp pide `telefono` `+519XXXXXXXX` y `"acepto": true`, y guarda la fecha del consentimiento.
- Cada 15 minutos, una vez pasada la hora de la empresa (hora de Lima), se envía un resumen por usuario, canal y día con sus avisos no descartados.
  - El correo lista hasta 50 avisos con su monto.
  - El WhatsApp usa una plantilla con cuatro parámetros: empresa, vencidos, por vencer y hasta tres títulos. No lleva montos.
- Un envío queda en uno de tres estados:
  - `OMITIDO`: el usuario no tiene avisos o el canal no está configurado en la plataforma.
  - `FALLIDO`: el envío falló; se reintenta en el día hasta 3 intentos.
  - `ENVIADO`.
- `GET /api/v1/avisos/envios?desde&hasta` muestra los envíos propios, o los de toda la empresa con GESTIONAR. El destino aparece enmascarado.

**Canales de la plataforma** (operadores, `/api/v1/plataforma/notificaciones`). `GET /canales` dice si el correo y WhatsApp están configurados, con el origen enmascarado y sin credenciales. `POST /envio-prueba` con `{"canal": "CORREO", "destino": "yo@dominio.pe"}` envía un mensaje de prueba. `POST /procesamiento?empresaId&momento` procesa los resúmenes en ese momento. Las credenciales van solo en variables de entorno:

| Variable | Uso |
|---|---|
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | Servidor SMTP. Para STARTTLS: `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=true` |
| `NOTIFICACIONES_CORREO_REMITENTE` | Remitente de los resúmenes. Sin él, el correo queda sin configurar |
| `NOTIFICACIONES_URL_APP` | Enlace a la bandeja en el correo (opcional) |
| `WHATSAPP_TOKEN`, `WHATSAPP_PHONE_NUMBER_ID`, `WHATSAPP_PLANTILLA` | WhatsApp Cloud API de Meta y nombre de la plantilla aprobada (idioma `es`) |
| `WHATSAPP_NUMERO` | Número de WhatsApp Business, solo para mostrarlo enmascarado |
| `WHATSAPP_URL_BASE` | Por defecto `https://graph.facebook.com/v21.0` |

## Precios y promociones (módulo `PRECIOS`)

El módulo viene en los planes PRUEBA y PRO y depende de `VENTAS`. Sus permisos son `PRECIOS:VER` (consultas y reportes), `PRECIOS:CAMBIAR` (precios, lotes y márgenes) y `PRECIOS:PROMOCIONES` (promociones y cupones). Con el módulo inactivo, sus rutas responden 403 y la venta detallada calcula sin promociones. El catálogo sigue guardando el historial de precios aunque el módulo esté inactivo.

**Precios** (`/api/v1/precios`):

- `GET /productos/{id}` muestra el precio vigente, los costos (promedio y último de compra), el margen objetivo con su origen (`PRODUCTO`, `CATEGORIA` o `EMPRESA`), el margen real, el precio sugerido y los cambios programados. `GET /productos/{id}/historial` lista cada cambio con su origen: `CATALOGO` (edición del producto), `CAMBIO`, `PROGRAMADO` o `LOTE`.
- `PUT /productos/{id}` con `{"precio": 28.00, "motivo": "Subió el proveedor"}` cambia el precio al momento. Con `"desde": "2027-07-25"` lo programa: la fecha debe ser futura y no puede haber otro cambio pendiente ese día (409 `PRECIO_PROGRAMADO_DUPLICADO`). `DELETE /programados/{id}` cancela uno pendiente. Los programados se aplican cada 15 minutos y, por si la tarea se atrasa, también al calcular cada venta.
- `POST /lotes/simulacion` y `POST /lotes` reciben `{"categoriaId"}` o `{"productoIds": […]}` con `"modo": "PORCENTAJE", "porcentaje": 8` o `"modo": "SUGERIDO"`, y opcionalmente `desde` y `motivo`. La simulación no guarda nada. Se omiten los productos sin cambio (`SIN_CAMBIO`), los que no tienen costo al usar el sugerido (`SIN_COSTO`) y los que no tienen precio al usar un porcentaje (`SIN_PRECIO`). El precio sugerido sí completa a uno sin precio; si no cambia ninguno, responde 422 `LOTE_SIN_CAMBIOS`.
- `GET /margen-bajo?categoriaId=` lista los productos activos con costo cuyo margen real está por debajo del objetivo, con el precio sugerido y la diferencia. La categoría incluye sus subcategorías. Los productos sin precio no salen aquí.

**Margen objetivo y precio sugerido.** El sugerido es `costo × (1 + margen/100)`, redondeado hacia arriba al múltiplo configurado. El margen real es `(precio − costo) × 100 / costo`. Un producto sin costo no tiene sugerido.

- `GET`/`PUT /margenes` con `{"margenEmpresa": 30, "baseCosto": "PROMEDIO", "redondeo": "0.10"}`. `baseCosto` es `PROMEDIO` o `ULTIMA_COMPRA`; esta última usa el costo del último ingreso por compra o inventario inicial, o el promedio si no hay ninguno. `redondeo` es `0.10`, `0.50`, `1.00` o `NINGUNO`.
- `PUT /margenes/categorias/{id}` y `PUT /margenes/productos/{id}` con `{"porcentaje": 40}` (de 0 a 1000); `DELETE` los quita. Gana el margen del producto, luego el de su categoría o la categoría padre más cercana, y por último el de la empresa.
- Los valores por defecto vienen de los parámetros `MARGEN_OBJETIVO` (30), `BASE_COSTO_PRECIO` (`PROMEDIO`) y `REDONDEO_PRECIO` (`0.10`).

**Promociones** (`/api/v1/promociones`). Cada promoción tiene `nombre`, `desde` y `hasta` (inclusive), `dias` opcionales (`LUNES` a `DOMINGO`), `sedes` opcionales y un alcance de `productos`, `modelos` y/o `categorias`. Un modelo abarca todas sus variantes, incluso las que se generen después, y una categoría incluye sus subcategorías. Hay tres tipos:

| Tipo | Campos | Descuento de la línea |
|---|---|---|
| `DESCUENTO` | `porcentaje` (0–100] o `monto` por unidad | Porcentaje del importe, o monto × cantidad sin pasar el importe |
| `NXM` | `lleva` y `paga` (N > M ≥ 1) | Grupos completos × (N − M) × precio |
| `PRECIO_CANTIDAD` | `escalas: [{"desde": 6, "precio": 3.00}, …]` crecientes | (precio base − precio de la escala alcanzada) × cantidad |
| `PRECIO_OFERTA` | `precioOferta` (> 0) | (precio base − precio de oferta) × cantidad; nada si la oferta no baja el precio |

**Canales, horario y cupo.** Cualquier promoción acepta además:

- `canales`: `MOSTRADOR`, `WHATSAPP` y/o `WEB`. Vacío = todos. La venta de mostrador es `MOSTRADOR` y la que entrega un pedido de la tienda web lleva el canal del pedido.
- `horaDesde` y `horaHasta` (hora de Lima): rige solo en esa franja de cada día. Van las dos, y el fin debe ser mayor que el inicio. Así se arma una oferta relámpago, por ejemplo un polo a 29.90 solo por WhatsApp de 12:00 a 14:00.
- `cupo`: unidades con promoción en toda su vigencia. `GET /{id}` muestra `cupoRestante`. El cupo se toma con bloqueo, así que dos ventas o pedidos a la vez no lo pasan. Si una línea pide más de lo que queda, se parte: lo que alcanza va con promoción y el resto a precio normal, en otra línea.
- `maxPorPedido`: unidades con promoción por venta o pedido; lo demás de la línea va a precio normal.

Una promoción con usos tampoco puede cambiar sus canales, su horario, su precio de oferta, su cupo ni su máximo por pedido (409 `PROMOCION_CON_USOS`).

- `POST`, `PUT /{id}` y `PATCH /{id}/estado {"estado": "PAUSADA" | "ACTIVA"}` (PROMOCIONES); `GET ?estado&vigentes` y `GET /{id}` (VER). Una promoción ya aplicada en ventas solo puede cambiar el nombre, pausarse o terminar antes; cualquier otro cambio responde 409 `PROMOCION_CON_USOS`.
- `GET /uso?desde&hasta&sedeId` (VER) da por promoción las líneas, unidades y descuento, y por cupón los usos y el descuento, sin las ventas anuladas.

**Cupones** (`/api/v1/cupones`). `{"codigo": "BIENVENIDO10", "tipo": "PORCENTAJE", "valor": 10, "tope": 20, "minimo": 50, "limiteUsos": 100, "acumulable": true, "desde", "hasta"}`. El código es único sin distinguir mayúsculas. `tipo` es `PORCENTAJE` (con `tope` opcional) o `MONTO`. Un cupón no acumulable solo descuenta sobre las líneas sin promoción. `GET` muestra los usos y los disponibles. Un cupón ya usado no puede cambiar su código, su descuento ni alargar su vigencia (409 `CUPON_CON_USOS`). `PATCH /{id}/estado {"activo": false}` lo desactiva; un cupón desactivado no se reactiva (422 `CUPON_NO_REACTIVABLE`). `canales` lo limita a esos canales; usado en otro, no aplica con el motivo `CANAL`.

**En la venta detallada:**

- Cada línea recibe la promoción vigente de mayor descuento. En un empate gana la que termina antes y luego la más antigua. Una línea con descuento manual o con un precio distinto del base no recibe promoción. Con el descuento de personal, la línea recibe el mayor entre ese descuento y la promoción, sin sumarlos. La línea guarda `origenDescuento` (`PROMOCION`, `PERSONAL`, `MANUAL` o `NINGUNO`) y la promoción.
- `POST /api/v1/ventas` acepta `"cupon": "bienvenido10"`. El cupón se evalúa sobre lo que queda después de los descuentos de línea, y la venta guarda `cupon` y `descuentoCupon` aparte: `total = subtotal − descuento − descuentoCupon`. Si el cupón no aplica, la venta se rechaza con 422 `CUPON_NO_VALIDO` y `motivo`: `NO_EXISTE`, `INACTIVO`, `NO_VIGENTE`, `VENCIDO`, `MONTO_MINIMO` (con `falta`), `AGOTADO` o `SIN_LINEAS_APLICABLES`. El último uso de un cupón se bloquea, así que dos ventas a la vez no lo pasan del límite. Sin el módulo, un cupón responde 422 `CUPONES_NO_DISPONIBLES`.
- `POST /api/v1/ventas/calculo` (VENTAS:CREAR) recibe el mismo cuerpo con los pagos opcionales y devuelve las líneas, el cupón (`aplicado`, `motivo`) y los totales sin guardar nada.
- La venta guarda su `canal`. `POST /api/v1/ventas/calculo` y el cálculo de la tienda web reciben el canal y aplican solo las promociones y cupones de ese canal.
- Anular una venta libera sus usos de promociones y cupón, y devuelve su cupo.
- El resumen de ventas (`GET /api/v1/ventas/resumen`) trae `porCanal`; con `?canal=` deja solo las ventas detalladas de ese canal (otro valor da 400).
- El mismo resumen trae `porHora`: por cada hora de Lima (0 a 23) con ventas o devoluciones, su `total` neto, el número de `ventas` y las `devoluciones`. En varios días, cada hora suma la de todos. Lo que no tiene hora (reportes diarios y ventas sin registro) va en `sinHora`, así que las horas más `sinHora` dan siempre el `total`.
- El reporte diario acepta `descuentos` (≥ 0, por defecto 0), informativo y fuera del cuadre. El resumen de ventas muestra `descuentos` por día: los del reporte diario si lo hay, o los de línea y cupón de las ventas detalladas no anuladas.

**Campañas** (`/api/v1/campanas`; VER para consultar, PROMOCIONES para cambiar). Una campaña agrupa promociones y cupones de una fecha comercial, con sus canales y productos destacados:

- `POST` y `PUT /{id}` con `{"codigo": "DIA-MADRE-2027", "nombre", "descripcion", "desde", "hasta", "canales": [...], "destacados": [{"productoId"} | {"modeloId"}], "promociones": [ids], "cupones": [ids], "borrador": false}`. El código (3 a 40 letras, dígitos, `-` o `_`) es único sin distinguir mayúsculas (409). Van hasta 60 destacados. Una promoción o un cupón solo pueden estar en una campaña: si ya está en otra, 409 `PROMOCION_EN_OTRA_CAMPANA` con `campanaId`.
- El estado se calcula: `BORRADOR` (si se guardó así), `PROGRAMADA`, `ACTIVA`, `FINALIZADA` o `CANCELADA`. `GET ?estado` lista y `GET /{id}` consulta. Una campaña cancelada no se edita (422 `CAMPANA_CANCELADA`).
- `POST /{id}/cancelacion` pausa sus promociones activas y desactiva sus cupones; una ya finalizada da 422 `CAMPANA_FINALIZADA` y una ya cancelada, 409.
- `PUT /{id}/banner` (multipart `archivo`, hasta 2 MB, de 200 a 4000 px), `GET` y `DELETE /{id}/banner`.
- `GET /{id}/resultados?canal` da unidades, bruto, descuento, neto, costo y margen en total y por canal, solo en los canales de la campaña. Cuenta las líneas con una de sus promociones o cupones, o de un producto destacado, desde su inicio hasta hoy o su fin. Las compara con un período base de la misma duración justo antes, con los mismos productos, y da la variación % de unidades y venta neta (nula si la base es 0).
  - **Ventas sin costo.** Una línea que salió del inventario con costo 0 (por ejemplo, un producto que ingresó sin costo) o sin movimiento no tiene costo. `costo` y `margen` suman solo las líneas con costo, en total, por canal y en el período base; unidades, descuento y venta suman todas. Cada cifra trae `unidadesSinCosto` y `netoSinCosto`, y la respuesta lista en `productosSinCosto` (`productoId`, `codigo`, `nombre`, `unidades`, `neto`) lo vendido así en la campaña. Si nada de lo vendido en un canal o en el total tiene costo, su `costo` y su `margen` llegan vacíos; sin ventas, en 0. La regla va por línea: si un producto recibió su costo a mitad de la campaña, cuenta solo lo vendido después. Ejemplo: 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo dan venta neta 450.00, margen 180.00 y `netoSinCosto` 50.00. Un producto que de verdad costó 0 también cuenta como sin costo.
- `GET /calendario?desde&hasta&incluirOcultas` cruza las fechas especiales con las campañas que las cubren (por defecto un año; hasta 2 años).

**Fechas especiales** (`/api/v1/fechas-especiales`). La plataforma trae las fechas comerciales de Perú, fijas o móviles (Día de la Madre, segundo domingo de mayo; Black Friday; Semana Santa, a partir de la Pascua). La empresa puede agregar las suyas con `{"nombre", "mes", "dia", "anio"?}` (sin año, se repiten cada año; el 29 de febrero cae el 28 en años no bisiestos), editarlas y eliminarlas; las de la plataforma solo se ocultan con `PATCH /{id} {"oculta": true}` (editarlas da 422 `FECHA_DE_PLATAFORMA`). Si una fecha visible llega sin una campaña que la cubra, aparece en la bandeja de avisos (fuente `FECHA_ESPECIAL`, "… sin campaña") desde `DIAS_AVISO_FECHA_ESPECIAL` días antes (21 por defecto); al crear la campaña, el aviso se resuelve.

## Simuladores (módulo `SIMULADORES`)

El módulo viene en los planes PRUEBA y PRO y depende de `PRECIOS`. Sus permisos son `SIMULADORES:VER` (rentabilidad, escenarios y comparaciones; la rentabilidad se abre también con `INVENTARIO:COSTOS`) y `SIMULADORES:SIMULAR` (configuración, simulaciones, guardar y eliminar escenarios). Con el módulo inactivo, sus rutas responden 403. Todo usa las ventas detalladas no anuladas; el reporte diario no tiene productos y no entra.

**Rentabilidad** (`GET /api/v1/simuladores/rentabilidad?desde&hasta&sedeId&categoriaId&agrupar&orden&formato`, VER o `INVENTARIO:COSTOS`). Margen bruto, sin gastos fijos:

- Por producto (`agrupar=PRODUCTO`, por defecto) o por categoría (`CATEGORIA`, con una fila "Sin categoría"); `categoriaId` incluye sus subcategorías.
- Cada fila trae `unidades`, `ventaBruta`, `descuentos` (de línea), `cupon`, `ventaNeta = bruta − descuentos − cupón`, `costo`, `margen = neta − costo`, `margenVenta` (% de la venta neta), `margenCosto` (% del costo) y `participacion` (% del margen total), además de la fila `totales`.
- El cupón de una venta se reparte entre sus líneas según su importe neto, a céntimos; el redondeo queda en la línea mayor. El costo es el del kárdex al momento de la salida (el costo promedio de ese momento), así que una compra posterior no cambia el margen de lo ya vendido.
- `orden` es `MARGEN` (por defecto), `VENTA`, `UNIDADES` o `MARGEN_PORCENTAJE`. Por defecto, los últimos 30 días hasta hoy; el rango no puede pasar de 366 días.
- **Ventas sin costo.** Una línea que salió con costo 0 o sin movimiento no tiene costo, como en los resultados de una campaña. `costo` y `margen` de cada fila y del total suman solo las líneas con costo, y `margenVenta` se calcula contra la venta neta con costo. Cada fila y el total traen `unidadesSinCosto` y `ventaNetaSinCosto`. Si nada de una fila tiene costo, su `costo`, `margen`, `margenVenta`, `margenCosto` y `participacion` llegan vacíos, y al ordenar por `MARGEN` o `MARGEN_PORCENTAJE` va al final; si le pasa al total, también los del total. Sin ventas, costo y margen del total son 0. Ejemplo: 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo dan en el total venta neta 450.00, costo 220.00, margen 180.00, margen sobre la venta 45.00 y venta neta sin costo 50.00. El archivo descargado agrega la columna "Venta sin costo".
- El margen de la fuente `VENTAS_LINEAS` de los reportes personalizados y el del comparativo de sedes siguen la misma regla.

**Configuración** (`GET`/`PUT /api/v1/simuladores/configuracion`, SIMULAR): `{"estimacion": "MANUAL", "periodoBaseDias": 28}`. `estimacion` es `MANUAL` o `HISTORIAL` y `periodoBaseDias` va de 7 a 365 (parámetros `ESTIMACION_PROMOCIONES` y `PERIODO_BASE_DIAS`). Si una simulación no indica `baseDesde`/`baseHasta`, el período base son esos días terminando ayer.

**Simular una promoción** (`POST /api/v1/simuladores/simulacion-promocion`, SIMULAR):

```json
{"promocion": {"nombre": "Polos 15", "tipo": "DESCUENTO", "porcentaje": 15, "productos": ["…"],
               "desde": "2027-07-21", "hasta": "2027-07-30"},
 "baseDesde": "2027-06-22", "baseHasta": "2027-07-19", "aumento": 60}
```

- La promoción se valida igual que al registrarla y se usan los productos activos que alcanza.
- Unidades sin promoción = unidades del período base / días base × días en que rige la promoción (cuenta solo sus `dias` de la semana). Con promoción = esas unidades × (1 + aumento/100).
- El descuento por unidad sale de aplicar la promoción a cada línea vendida en el período base con el precio actual. Así un 3x2 solo descuenta a quien compraba de 3 en 3.
- El costo es el costo base de la configuración de precios (`PROMEDIO` o `ULTIMA_COMPRA`). Un producto sin costo sale con `sinCosto` y sin margen; uno sin ventas en el período, con `sinHistorialVentas`.
- Por producto y en total: `sinPromocion` y `conPromocion` (unidades, venta bruta, descuento, venta neta, costo, margen), `diferenciaMargen` y `aumentoEquilibrio` = margen por unidad sin promoción / con promoción − 1. Si el margen con promoción es ≤ 0, `aumentoEquilibrio` es nulo y `sinEquilibrio` es verdadero.
- Ejemplo: polo a 40.00 con costo 22.00, 2 por día, 15 % por 10 días y +60 %: sin promoción 20 unidades y margen 360.00; con promoción 32 unidades, descuento 192.00 y margen 384.00 (+24.00); equilibrio 50 %.
- Con `canales`, el período base y el aumento aprendido usan solo las ventas de esos canales. La respuesta trae `canales` y `porCanal` (el total de cada canal).
- Con `maxPorPedido`, cada línea del período base lleva descuento solo en esas unidades. Con `cupo`, solo esa cantidad de las unidades estimadas lleva la promoción y `cupo` dice `unidadesEstimadas`, `unidadesConOferta`, `agotado` y, si se agota, el `diaAgotamiento` de la vigencia y su fecha. Ejemplo: cupo de 50 con 10 por día durante 7 días se agota el quinto día. Cuando se agota, el descuento se reduce en la misma proporción en cada producto, en el total y en cada canal, y el margen de cada canal suma solo los productos con costo, como el total. Ejemplo: 10 % con cupo de 10 sobre 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo, en el mostrador, da margen con promoción 160.00 en el mostrador y en el total.

**Simular una campaña** (`POST /api/v1/simuladores/simulacion-campana`, SIMULAR): `{"campanaId", "baseDesde", "baseHasta", "aumento"}`. Simula a la vez las promociones activas de la campaña sobre sus productos (los que alcanzan sus promociones y los destacados) y en sus canales. Cada producto, canal y día toma la promoción de mayor descuento por unidad y el cupo de cada promoción limita su descuento. El `resultado` trae `sinPromociones`, `conPromociones` y `diferenciaMargen`, y el detalle por promoción (con `cupoAgotado`), por canal y por producto. El margen suma solo los productos con costo; los demás salen con `sinCosto` y sin margen, y su venta sí cuenta en los totales. Un producto con costo y sin ventas en el período base sale con margen 0.00. Una campaña sin promociones activas o sin productos da un error de validación.

**El aumento de ventas.** Con `MANUAL` es el `aumento` indicado (de −100 a 1000, por defecto 0) y `origenAumento` es `MANUAL`. Con `HISTORIAL` se aprende de las promociones que ya terminaron o llevan al menos 7 días. Por cada producto con al menos 5 unidades en los días del período base previos al inicio, el aumento es unidades por día durante la promoción / unidades por día antes − 1. Los aumentos se promedian ponderados por las unidades previas. Se buscan primero los mismos productos (`nivelAprendizaje: PRODUCTO`) y, si no hay, otros productos de sus categorías (`CATEGORIA`). La respuesta lista las `promocionesUsadas`. Sin historial suficiente se usa el aumento indicado (o 0), con `origenAumento: MANUAL` y `sinHistorial: true`.

**Simular un precio** (`POST /api/v1/simuladores/simulacion-precio`, SIMULAR): `{"productoIds": […]` o `"categoriaId"`, `"precio": 44` o `"porcentaje": 10`, `"variacionUnidades": -10, "desde": "2027-08-01", "baseDesde", "baseHasta"}`. Por producto da los márgenes por unidad actual y nuevo, el margen del período base con cada precio (las unidades nuevas son las del período × (1 + variación/100)), `unidadesEquilibrio` y `variacionEquilibrio` para igualar el margen actual, y el valor del stock a cada precio. Un precio ≤ costo sale con `bajoCosto` y sin unidades para igualar. `desde` es opcional y solo sirve para comparar después con lo real.

**Escenarios** (`/api/v1/simuladores/escenarios`):

- `POST` (SIMULAR) con `{"nombre": "Polos 15 % Fiestas Patrias", "tipo": "PROMOCION", "simulacion": {…}}`, donde `simulacion` es el cuerpo de `/simulacion-promocion`, de `/simulacion-precio` (`tipo: PRECIO`) o de `/simulacion-campana` (`tipo: CAMPANA`, que guarda el `campanaId`). El servidor recalcula y guarda los datos y el resultado: consultarlo después no lo recalcula aunque cambien los costos o las ventas. Un escenario de campaña guardado antes de que el margen dejara fuera los productos sin costo conserva el margen anterior y no marca `sinCosto`: hay que simular otra vez. Del mismo modo, un escenario de promoción con cupo agotado guardado antes del cambio `margen-ventas-sin-costo` conserva el margen por canal anterior, que contaba como ganancia el descuento no aplicado de los productos sin costo: hay que simular otra vez. El nombre es obligatorio, de hasta 120 caracteres.
- `GET` lista (más reciente primero) y `GET /{id}` consulta (VER); `DELETE /{id}` elimina (SIMULAR).
- `POST /{id}/promocion` con `{"nombre"}` opcional crea la promoción real con los datos del escenario. Exige SIMULADORES:SIMULAR y PRECIOS:PROMOCIONES (403 sin este último). Un escenario que ya creó su promoción responde 409 `ESCENARIO_CON_PROMOCION`; uno de precio, un error de validación.
- `GET /{id}/comparacion` (VER) compara lo estimado con lo vendido. Para una promoción, desde su inicio hasta hoy o su fin, solo en los días en que rige y en sus sedes; lo estimado se escala por los días transcurridos / días totales y `parcial` indica que la campaña sigue. Por producto y en total da `unidades`, `descuento`, `ventaNeta` y `margen`, cada uno con `estimado`, `real` y `desviacion` (%, nula si lo estimado es 0). Para un precio, desde su `desde` hasta hoy: unidades por día del período base × (1 + variación) × días transcurridos, y su margen. Para una campaña, desde su inicio hasta hoy o su fin, en sus canales: lo estimado se escala por los días transcurridos y la respuesta agrega `promociones` (lo real son las líneas con esa promoción) y `canales` (también los que vendieron sin historial, con estimado 0). Antes del inicio, o en un escenario de precio sin `desde`, responde 422 `ESCENARIO_NO_INICIADO`. Si algún producto no tiene costo, el margen queda vacío en el total y, en una campaña, también en sus promociones y canales. Si parte de lo vendido de un producto, una promoción o un canal salió sin costo (costo 0 o sin movimiento), su margen real y su desviación quedan vacíos y la fila trae `realSinCosto: true`; el total queda igual si le pasa a alguna fila. Lo estimado se sigue viendo, y unidades, descuento y venta neta comparan todo lo vendido. El archivo agrega la columna "Real sin costo" ("Sí" en esas filas).

**Exportación.** `formato=csv` o `formato=xlsx` en la rentabilidad, `GET /escenarios/{id}` y `GET /escenarios/{id}/comparacion` descarga el archivo (`Content-Disposition: attachment`) con encabezado, una fila por producto o categoría y la fila de totales. El CSV va en UTF-8 con BOM, separado por comas y con punto decimal. El Excel tiene una hoja con los montos como números y se escribe sin librerías externas. Otro formato da un error de validación en `formato`. Las clases de exportación (`Tabla`, `Csv`, `Xlsx`, `Pdf`, `Exportacion`) están en `pe.gestion.compartido.exportacion` y también las usan los reportes.

## Reportes personalizados (módulo `REPORTES`)

El módulo viene en los planes PRUEBA y PRO. Sus permisos son `REPORTES:VER` (catálogo de fuentes, listar, consultar, ejecutar y descargar) y `REPORTES:DISENAR` (guardar, cambiar, duplicar, eliminar y vista previa). Con el módulo inactivo, sus rutas responden 403. Los reportes son de la empresa: cualquiera con `REPORTES:VER` los ve, salvo los de fuentes que no puede usar.

**Fuentes** (`GET /api/v1/reportes/fuentes`). Cada módulo publica vistas de solo lectura `rpt_*` en la base de la empresa. Una fuente se puede usar si su módulo está activo y el usuario tiene su permiso de ver; si no, no aparece en el catálogo y usarla da 403. Las fechas van en hora de Lima.

**Filas de las sedes del usuario** (cambio `completar-filtros-por-sede`).
- La ejecución, la vista previa y la descarga traen solo las filas de las sedes del usuario, y todas con acceso total. Los subtotales, los totales, el conteo y el gráfico se calculan sobre esas filas.
- Cada vista tiene una columna oculta `sede_id`, que no es un campo del catálogo. `KARDEX` toma la sede del almacén.
- Las filas de toda la empresa, como los gastos fijos sin sede en `GASTOS`, las ve quien pueda usar la fuente, igual que en `GET /gastos-fijos`.
- Un filtro por una sede ajena, por ejemplo `sede IGUAL "CENTRO"` para un usuario de "NORTE", da un reporte vacío y no 403. Los reportes no reciben `sedeId`, y un reporte guardado por el dueño no falla para un encargado de otra sede.
- **Devoluciones entre sedes.** Una devolución registrada en "NORTE" de una venta de "CENTRO" sale en `VENTAS_DEVOLUCIONES` con la sede "NORTE", y su fila `DEVOLUCION` de `VENTAS_LINEAS` con la sede "CENTRO".
- Toda fuente nueva declara su columna de sede (`FuenteReporte.columnaSede()`), o `null` si es de toda la empresa.

| Fuente | Permiso | Una fila por |
|---|---|---|
| `VENTAS_LINEAS` | VENTAS:VER | línea de venta detallada no anulada, con cupón prorrateado, costo del kárdex, margen y venta sin costo (como la rentabilidad, ver abajo), su `canal` y su `campana` (la de su promoción o, si no tiene, la del cupón) |
| `VENTAS` | VENTAS:VER | venta detallada, anulada o no, con su `estado` y su `canal` |
| `VENTAS_PAGOS` | VENTAS:VER | medio de pago de una venta no anulada (`origen: DETALLADA`) o de un reporte diario (`REPORTE_DIARIO`) |
| `CUENTAS_POR_COBRAR`, `COBROS` | VENTAS:VER | cuenta por cobrar (con `diasAtraso`) y cobro |
| `STOCK` | INVENTARIO:VER | producto, almacén y ubicación con stock, valorizado al costo promedio y al precio (sin fecha) |
| `KARDEX` | INVENTARIO:VER | registro del kárdex, con entrada, salida, importe y saldo |
| `COMPRAS_LINEAS` | COMPRAS:VER | línea de compra no anulada |
| `CUENTAS_POR_PAGAR` | COMPRAS:VER | documento por pagar, con `diasAtraso` mientras queda saldo |
| `CAJA_MOVIMIENTOS`, `CIERRES_CAJA` | CAJA:VER | movimiento de caja (tipo, categoría, naturaleza, medio) y sesión de caja |
| `GASTOS` | FINANZAS:VER | obligación de gasto fijo: `PENDIENTE`, `PAGADA`, `VENCIDA` u `OMITIDA` (un recibo que no llegó usa el monto estimado) |

**Líneas sin costo en `VENTAS_LINEAS`.** Una línea cuyo producto salió del inventario con costo 0, sin movimiento, o cuya parte del costo, repartida a 4 decimales como en la rentabilidad, da 0.0000, trae vacíos `costo` y `margen`, y su venta neta en `ventaSinCosto` ("Venta sin costo"); las demás traen 0 en ese campo. Una fila `DEVOLUCION` usa el costo de su ingreso, que vuelve con el de la venta, y sus montos son negativos. `SUMA` y `PROMEDIO` saltan los vacíos, un grupo sin ningún costo queda con el margen vacío y el orden lo deja al final. Sin devoluciones, la suma del margen es la de la rentabilidad. Ejemplo: 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo suman venta neta 450.00, costo 220.00, margen 180.00 y venta sin costo 50.00.
- **Porcentaje de ganancia sobre la venta:** `margen / (ventaNeta - ventaSinCosto) * 100`, que en el ejemplo da 45.00. Con `margen / ventaNeta * 100` da 40.00, más bajo que el real cuando hay ventas sin costo.
- **Reportes guardados** (cambio `margen-reportes-sin-costo`): no cambian solos. Un promedio de margen ya no cuenta las líneas sin costo, un porcentaje calculado sobre `ventaNeta` baja si las hay, y un filtro "costo igual a 0" ya no las encuentra: se usa `VACIO`.

**Costos y ganancia.** Sin `INVENTARIO:COSTOS` no se entregan `costo`, `margen` y `ventaSinCosto` de `VENTAS_LINEAS`; `costoPromedio` y `valorCosto` de `STOCK`; ni `costoUnitario`, `importe` y `costoPromedio` de `KARDEX`:
- No están en el catálogo de fuentes.
- Un reporte guardado que los usa se consulta, se ejecuta y se descarga sin esas columnas ni los cálculos, filtros, órdenes y series del gráfico que dependen de ellas. La respuesta trae `costosOcultos: true` y el PDF dice "Sin costos ni ganancia". Al quitar un filtro, el reporte puede traer más filas.
- Un reporte que se queda sin columnas, o que agrupa por un costo, no aparece en la lista y abrirlo da 403.
- Guardar o previsualizar un diseño con costos, filtrar por uno al ejecutar, y cambiar, duplicar o eliminar un reporte que los tiene da 403 `COSTOS_NO_PERMITIDOS`.
- Toda fuente nueva marca sus campos de costo con `Campo.deCosto()`.

De cada fuente se ven `codigo`, `nombre`, `grupo`, `campoFecha` y sus `campos` (`codigo`, `etiqueta`, `tipo` `TEXTO`|`ENTERO`|`DECIMAL`|`DINERO`|`FECHA`|`BOOLEANO` y `valores` si es una lista cerrada).

**Diseño** (`definicion`):

```json
{"columnas": [{"codigo": "categoria", "etiqueta": "Categoría"},
              {"codigo": "ventaNeta", "agregado": "SUMA"},
              {"codigo": "margen", "agregado": "SUMA"},
              {"codigo": "margenPct", "formula": "margen / ventaNeta * 100", "etiqueta": "Margen %"}],
 "filtros": [{"campo": "fecha", "operador": "RELATIVO", "relativo": "MES_ANTERIOR"},
             {"campo": "categoria", "operador": "EN_LISTA", "valores": ["Polos", "Gorras"]}],
 "agrupar": ["categoria"],
 "orden": [{"columna": "ventaNeta", "direccion": "DESC"}],
 "grafico": {"tipo": "BARRAS", "series": ["ventaNeta"]}}
```

- **Columnas** (1 a 30): un campo de la fuente o una calculada (`formula` y un código nuevo); `etiqueta` de hasta 60 caracteres.
- **Filtros** (hasta 20, se cumplen todos): `IGUAL`, `DISTINTO`, `EN_LISTA` (`valores`), `VACIO` y `NO_VACIO` para todo tipo; `CONTIENE` y `EMPIEZA` para texto; `MAYOR`, `MAYOR_IGUAL`, `MENOR`, `MENOR_IGUAL` y `ENTRE` (`valores: [desde, hasta]`) para números y fechas. Las fechas van como `AAAA-MM-DD`.
- **Fechas relativas**: `"operador": "RELATIVO"` con `relativo` `HOY`, `AYER`, `ULTIMOS_N_DIAS` (con `dias`, de 1 a 3660, incluye hoy), `SEMANA_ACTUAL`, `SEMANA_ANTERIOR` (de lunes a domingo), `MES_ACTUAL`, `MES_ANTERIOR` o `ANIO_ACTUAL`. Se resuelven en cada ejecución con la fecha de Lima y los períodos actuales terminan hoy.
- **Orden**: hasta 3 columnas `ASC` o `DESC`; por defecto la primera ascendente; los vacíos al final.
- **Agrupación**: por 1 o 2 columnas; una fecha agrupada puede llevar `periodo` `DIA`, `SEMANA`, `MES` o `ANIO` (etiquetas `AAAA-MM-DD`, `AAAA-Wnn`, `AAAA-MM`, `AAAA`). Las demás columnas llevan `agregado`: `SUMA` o `PROMEDIO` (números) y `CONTEO`, `MINIMO` o `MAXIMO` (cualquiera). El resultado trae los grupos, el subtotal de cada grupo del primer nivel cuando hay dos y el total; al ordenar por una columna agregada, los grupos del primer nivel se ordenan por su subtotal. Sin agrupar, cada columna puede pedir un `total` con los mismos agregados, calculado sobre todas las filas.
- **Fórmulas** (hasta 300 caracteres): números, `+ - * /`, paréntesis y códigos de columnas numéricas no calculadas del reporte. Se redondean a 2 decimales y una división entre 0 queda vacía. Agrupado, usan los valores agregados.
- **Gráfico** (solo agrupado): `BARRAS`, `LINEAS` o `TORTA`, con 1 a 3 series numéricas agregadas o calculadas (`TORTA`, una). Las categorías salen de la primera agrupación; se devuelven hasta 50, con `truncado`.

Un diseño no válido da un error de validación con la ruta del elemento, por ejemplo `columnas[1].codigo` o `filtros[0].operador`.

**Rutas** (`/api/v1/reportes`):

- `GET` lista y `GET /{id}` consulta (VER). `POST` y `PUT /{id}` con `{"nombre", "descripcion", "fuente", "definicion"}`, `DELETE /{id}` y `POST /{id}/duplicado` ("<nombre> (copia)") son de DISENAR. El nombre (hasta 120) es único sin distinguir mayúsculas: repetido, 409 `REPORTE_DUPLICADO`.
- `POST /{id}/ejecucion` (VER) con `{"filtros": […], "pagina": 0, "tamano": 100}`, todo opcional. Un filtro adicional sobre un campo que el reporte ya filtra reemplaza a los guardados de ese campo; el reporte guardado no cambia. Sin agrupar se pagina (100 por defecto, hasta 500) con `totalFilas` y `totalPaginas`.
- `POST /vista-previa` (DISENAR) con `{"fuente", "definicion", "pagina", "tamano"}` ejecuta sin guardar.
- El resultado trae `columnas` (`codigo`, `etiqueta`, `tipo`), `filas` (`nivel` `DETALLE`|`SUBTOTAL`|`TOTAL` y `valores`), `totales` y `grafico` (`tipo`, `categorias`, `series` con `nombre` y `valores`, `truncado`) y `costosOcultos`.
- Límites: más de 5000 grupos da 422 `REPORTE_DEMASIADO_GRANDE` con `grupos`; una consulta de más de 30 segundos se cancela con 422 `REPORTE_TIEMPO_AGOTADO`. Se configuran con `reportes.max-grupos` y `reportes.tiempo-maximo-ms`. Cada usuario corre hasta 2 reportes a la vez y cada empresa hasta 4 (ver [Topes de rangos, tamaños y ejecuciones](#topes-de-rangos-tamaños-y-ejecuciones)).

**Descarga** (`POST /api/v1/reportes/{id}/exportacion?formato=xlsx|csv|pdf`, VER) con `{"filtros": […]}` opcional. Tiene todas las filas, con "Subtotal <grupo>" tras cada grupo del primer nivel y "Total" al final (sin agrupar, si alguna columna tiene total). El archivo se llama como el reporte más la fecha de hoy. El Excel tiene números y fechas reales; el CSV va en UTF-8 con BOM, comas, punto decimal y fechas `AAAA-MM-DD`. El PDF se escribe sin librerías: nombre del reporte, filtros con las fechas ya resueltas, fecha y hora de generación, encabezado repetido en cada página, A4 vertical hasta 6 columnas y horizontal desde 7, "Página n de m", textos recortados con "…" y montos a la derecha con 2 decimales. Más de 50 000 filas da 422 `REPORTE_DEMASIADO_GRANDE` con `filas` (`reportes.max-filas-exportacion`).

## Tienda web (módulo `TIENDA_WEB`)

Cada empresa puede publicar una tienda en línea sin cuentas de cliente. El visitante arma su carrito y elige cómo pedir: por WhatsApp (el pedido se registra y se abre el chat con el mensaje armado) o por la web. La tienda confirma y entrega cada pedido desde una bandeja, y la entrega queda como venta. El módulo viene en los planes PRUEBA y PRO y depende de `VENTAS` e `INVENTARIO`. Sus permisos son `TIENDA_WEB:CONFIGURAR` (configuración, apariencia, entregas y productos publicados) y `TIENDA_WEB:PEDIDOS` (bandeja, teléfonos bloqueados y rechazos). Entregar exige además `VENTAS:CREAR`.

**Configuración** (`/api/v1/tienda-web`, CONFIGURAR).
- `GET` y `PUT` con `{slug, nombre, descripcion, whatsapp, horario, bienvenida, mediosPago, canales, color, modoReserva, horasConfirmar, horasReserva, modoDisponibilidad, umbral, cantidadMaxima, maxPendientes, pedidosTelefonoDia, pendientesTelefono, mostrarCupo, pagoEnLinea, minutosPago}`.
  - `slug` es la dirección pública: de 3 a 40 caracteres, con minúsculas, dígitos y guiones. No puede ser una palabra reservada (`api`, `admin`, `www`…), que da 400. Es única en la plataforma: si otra empresa la usa, 409 `DIRECCION_EN_USO`.
  - `whatsapp` va como `+519XXXXXXXX`. `canales` acepta `WHATSAPP` y `WEB`; `WHATSAPP` exige el número (422 `WHATSAPP_REQUERIDO`).
  - `mediosPago` son medios de la lista `MEDIO_PAGO`, sin los de a cuenta, planilla ni pago en línea.
  - `pagoEnLinea` ofrece el pago en línea en el canal `WEB` (422 `PAGO_EN_LINEA_SOLO_WEB` sin ese canal) y `minutosPago` (10 a 60, 30) es el tiempo para pagar; la vista trae `pagoEnLineaEstado` con `disponible` y `prueba`. Ver [Pagos en línea](#pagos-en-línea-módulo-pagos_en_linea).
  - `modoReserva` es `SIN_RESERVA`, `AL_CONFIRMAR` (por defecto) o `AL_PEDIR`. `horasConfirmar` va de 1 a 72 (24 por defecto) y es el plazo para confirmar un pedido antes de que venza. `horasReserva` va de 1 a 168 (48) y es lo que dura la reserva de un pedido confirmado.
  - `modoDisponibilidad` es `SOLO_ESTADO`, `POCAS_UNIDADES` (por defecto) o `CANTIDAD`, con un `umbral` de 1 a 20 (3).
  - `cantidadMaxima` por producto va de 1 a 999 (10). `maxPendientes` es el tope de pedidos pendientes de la tienda, de 10 a 200 (50). `pedidosTelefonoDia` (5) y `pendientesTelefono` (2) no pueden pasar de los máximos globales `TIENDA_WEB_MAX_PEDIDOS_TELEFONO_DIA` (20) y `TIENDA_WEB_MAX_PENDIENTES_TELEFONO` (5).
- `PATCH /tienda-web/estado {publicada}`. Para publicar se necesitan dirección, nombre, un canal válido, un medio de pago, una forma de entrega y algún producto publicado; si falta algo, 422 `TIENDA_INCOMPLETA` con `faltantes` (`DIRECCION`, `NOMBRE`, `CANALES`, `MEDIOS_PAGO`, `ENTREGA`, `PRODUCTOS`).
- **Apariencia.** `PUT /logo` (multipart `archivo`, hasta 1 MB, de 64 a 2000 px) y `DELETE /logo`. `POST /banners` (multipart `archivo` de hasta 2 MB, más `titulo`, `categoriaId` o `modeloId`, `orden`, `desde` y `hasta`), con un máximo de 5 (422 `LIMITE_BANNERS`). `PUT /banners/{bannerId}` y `DELETE /banners/{bannerId}`. La tienda pública muestra solo los banners vigentes.
- **Entregas.** `PUT /recojos/{sedeId} {almacenId}` habilita el recojo en una sede activa (si no lo está, 422 `SEDE_INACTIVA`) y `DELETE /recojos/{sedeId}` lo quita. `POST /zonas` y `PUT /zonas/{zonaId}` con `{nombre, costoEnvio, minimo, sedeId, almacenId, activo}` definen las zonas de delivery; un nombre repetido da 409 `ZONA_EXISTENTE`. El almacén de cada forma de entrega es el que da la disponibilidad y del que sale el pedido. Hace falta acceso a la sede indicada y, al cambiar una zona, también a la sede que la atiende hoy; si no, 403 `SEDE_NO_PERMITIDA`.
- **Productos publicados.**
  - `GET /publicaciones` lista lo publicado.
  - `PUT /productos/{productoId}` publica un producto suelto, con `{descripcion, orden, destacado}`. Una variante no se publica sola (422 `VARIANTE_DE_MODELO`). `DELETE /productos/{productoId}` lo despublica.
  - `POST /categorias/{categoriaId}/publicacion` publica los productos activos de la categoría y de sus subcategorías y devuelve cuántos.
  - `PUT /modelos/{modeloId}` publica un modelo con todas sus variantes activas, también las que se generen después. `PUT` y `DELETE /modelos/{modeloId}/exclusiones/{productoId}` excluyen una variante o la vuelven a incluir.

**Fotos de productos** (módulo `INVENTARIO`, `/api/v1/productos/{productoId}/fotos`).
- `POST` sube una foto (multipart `archivo`). El tipo se detecta por el contenido (JPEG, PNG o WebP), no por el nombre ni la cabecera. Cada foto pesa hasta 2 MB, mide de 200 a 4000 px por lado, y van hasta 5 por producto (422 `LIMITE_FOTOS`).
- `PUT /orden {fotos: [...]}` las ordena y `DELETE /{fotoId}` elimina una.
- `GET /{fotoId}` sirve la imagen con `ETag`, `Cache-Control` y `X-Content-Type-Options: nosniff`.
- Los archivos se guardan en disco bajo `ARCHIVOS_DIR`, separados por empresa y con nombres que genera el servidor.

**Tienda pública** (`/api/v1/publico/tiendas/{slug}`, sin sesión). El filtro de empresa resuelve la dirección y exige que la empresa esté activa, que su esquema esté sano, que la tienda esté publicada y que el módulo esté activo. Si algo falla, 404 `TIENDA_NO_DISPONIBLE`. Cualquier token que llegue se ignora, así que una sesión de otra empresa no cambia la tienda resuelta.

| Ruta | Devuelve |
|---|---|
| `GET` | Datos, canales, formas de entrega, medios de pago, banners vigentes, `captchaClave`, `cantidadMaxima` y `pagoEnLinea` (`disponible`, `prueba`) |
| `GET /categorias` | Categorías con productos publicados |
| `GET /productos?categoriaId&q&destacados&sedeId&zonaId&pagina&tamano` | Artículos paginados (hasta 48). Cada modelo es un solo artículo con rango de precios. La búsqueda no distingue tildes |
| `GET /productos/{productoId}`, `GET /modelos/{modeloId}` | Detalle con fotos, precio vigente con la promoción del día y disponibilidad; el modelo, con atributos y combinaciones. Si el precio cambia entre los canales de la tienda, `preciosPorCanal`; con una oferta, `oferta` con `hasta`, `horaFin` y, si la tienda tiene `mostrarCupo`, `cupoRestante` |
| `GET /campanas/{codigo}`, `GET /campanas/{codigo}/banner` | Página de una campaña activa en algún canal de la tienda: nombre, descripción, vigencia, banner, destacados publicados con su precio y promociones vigentes. Si no, 404 |
| `GET /fotos/{fotoId}`, `GET /logo`, `GET /banners/{bannerId}/imagen` | Imágenes, solo de productos publicados y banners vigentes |
| `POST /calculo-carrito {canal, lineas, entrega, cupon}` | Cálculo sin guardar: líneas válidas o no, con su motivo y advertencias (`CANTIDAD_MAXIMA`, `SIN_STOCK`), cupón con motivo, envío, total, `minimoAlcanzado` y `faltaMinimo` |
| `POST /pedidos` | Registro del pedido |
| `GET /pedidos/{numero}?codigo=` y `POST /pedidos/{numero}/cancelacion {codigo}` | Seguimiento y cancelación por el cliente |
| `GET /pedidos/{numero}/pago?codigo=` | Retorno desde la pasarela: consulta el cobro y muestra el pedido con su pago |

Nada de esto muestra el costo ni el stock. La disponibilidad sale del almacén de la forma de entrega elegida, descuenta las reservas vigentes y se muestra según el modo de la tienda: `DISPONIBLE`, `ULTIMAS_UNIDADES` o `AGOTADO`, y en modo `CANTIDAD` la cantidad cuando está en el umbral o por debajo.

**Registro del pedido** (`POST …/pedidos` con la cabecera `Idempotency-Key`).
- El cuerpo es `{canal, lineas, entrega: {tipo: RECOJO|DELIVERY, sedeId|zonaId}, direccion, referencia, medioPago, nombre, telefono, nota, cupon, totalVisto, captcha}`.
- El servidor vuelve a calcular todo. Responde 422 `CANAL_NO_HABILITADO`, `PRODUCTO_NO_DISPONIBLE`, `CANTIDAD_MAXIMA`, `CUPON_NO_VALIDO`, `SIN_STOCK` o `PEDIDO_MINIMO` (con `falta`), y 409 `PRECIOS_CAMBIARON` con el cálculo nuevo si el total no es el que vio el cliente.
- Los números son `WEB-000001`, consecutivos y sin huecos. El código de seguimiento tiene 8 caracteres y solo se guarda su hash. Los precios quedan congelados en el pedido.
- La respuesta trae `numero`, `codigo`, `seguimiento` (con `TIENDA_WEB_URL_PUBLICA` si está definida), el `pedido` y, según el canal:
  - `WHATSAPP`: `enlaceWhatsapp` a `wa.me` con el mensaje del pedido, de hasta 20 líneas de productos.
  - `WEB`: `enlaceConsulta`, un enlace opcional para escribir a la tienda.
- Después del commit se avisa a la tienda por WhatsApp con la plantilla `WHATSAPP_PLANTILLA_PEDIDO`. El resultado queda en el pedido (`aviso`: `ENVIADO`, `FALLIDO` con el error, o `NO_CONFIGURADO`), y un aviso fallido no deshace el pedido.
- Seguimiento: un número o un código equivocado responden igual, 404, y el código se compara en tiempo constante. El teléfono del cliente se muestra enmascarado (`+51 9** *** 678`). El cliente solo puede cancelar mientras el pedido está `PENDIENTE` (409 `PEDIDO_NO_CANCELABLE`). El seguimiento sigue disponible aunque la tienda se despublique.

**Estados y reservas.** `PENDIENTE` → `CONFIRMADO` → `LISTO` → `ENTREGADO`. Se puede llegar a `CANCELADO` desde los tres primeros. `VENCIDO` es un pedido pendiente que nadie confirmó en `horasConfirmar`. Con pago en línea el pedido empieza `ESPERANDO_PAGO` y pasa a `PAGADO`, `EXPIRADO` o `PAGADO_SIN_STOCK` (ver Pagos en línea). Los cambios toman el pedido con bloqueo de fila. Según `modoReserva`:
- `SIN_RESERVA`: confirmar no reserva y la respuesta trae los `faltantes`.
- `AL_CONFIRMAR`: confirmar reserva el stock por `horasReserva`.
- `AL_PEDIR`: el registro ya reserva por `horasConfirmar`, y confirmar extiende la reserva.

Las reservas se descuentan de la disponibilidad de la tienda web. La venta en mostrador no las toma en cuenta. Cada 5 minutos un proceso vence los pedidos sin confirmar, libera sus reservas y marca las reservas vencidas de los confirmados, que se pueden renovar. Los pedidos pendientes, los de reserva vencida y los confirmados con más de 2 días sin entregar aparecen en la bandeja de avisos como fuente `PEDIDO_WEB`.

**Gestión de pedidos** (`/api/v1/pedidos-web`, PEDIDOS).
- `GET ?estado&canal&desde&hasta&entrega&sedeId&q` lista los pedidos en orden de llegada; `q` busca por número, nombre o teléfono. `GET /cantidad-pendientes` cuenta los pendientes de las sedes del usuario. Abrir, ajustar, confirmar, renovar la reserva, cambiar el estado, entregar o cancelar un pedido de una sede sin acceso responde 403 `SEDE_NO_PERMITIDA`, sin datos del pedido.
- `GET /{pedidoId}` da el detalle, con la disponibilidad actual de cada línea, el historial, el aviso, la venta y su estado.
- `POST /{pedidoId}/ajuste {lineas: [{lineaId, cantidad}], motivo}` baja cantidades o quita líneas de un pedido `PENDIENTE`, con sus precios. El cupón se vuelve a evaluar y el cliente ve el ajuste en el seguimiento.
- `POST /{pedidoId}/confirmacion {quitarCupon?}` confirma el pedido y reserva según el modo. También valida de nuevo el cupón y aparta su uso: un cupón con límite cuenta los pedidos confirmados. Si el cupón ya no vale, responde 422 `CUPON_NO_VALIDO`; con `quitarCupon: true` se confirma sin él.
- `POST /{pedidoId}/renovacion-reserva` renueva la reserva. `PATCH /{pedidoId}/estado {estado: LISTO}` marca el pedido listo.
- `POST /{pedidoId}/entrega {pagos?, cajaId?}` registra la venta en la misma transacción. Por defecto se paga con el medio del pedido por el total.
  - La venta tiene los precios congelados, `cargoEnvio` aparte dentro del total, `origen: WEB` y el número del pedido.
  - Saca el stock, libera la reserva y pasa a la venta el uso del cupón. El envío no cuenta como venta de productos en los reportes por producto ni en la rentabilidad.
  - Si la venta se rechaza (por ejemplo, 422 `SIN_STOCK`), el pedido sigue igual, con su reserva.
  - Anular esa venta devuelve el stock y el cupón.
- `POST /{pedidoId}/cancelacion {motivo}` cancela el pedido y libera la reserva y el cupón.
- **Cupo de las ofertas.** Registrar un pedido toma el cupo de sus ofertas; si otro pedido lo tomó antes, 409 `PRECIOS_CAMBIARON` con el cálculo nuevo. Ajustar el pedido devuelve la diferencia. Cancelarlo, que venza o que expire su reserva lo devuelve; renovar la reserva lo vuelve a tomar si alcanza (si no, el pedido conserva sus precios y el historial lo dice). Al entregarlo, el cupo pasa a la venta.

**Protección.** El registro aplica los controles en este orden y guarda cada rechazo con su motivo y el teléfono enmascarado:
1. Límite por IP (`TIENDA_WEB_PEDIDOS_HORA`, 5 registros por hora y tienda).
2. Campo trampa `sitioWeb` (400 `SOLICITUD_INVALIDA`).
3. Formato.
4. Idempotencia: la misma clave en 24 horas devuelve el mismo pedido y su código; con otro contenido, 409 `CLAVE_REUTILIZADA`.
5. Teléfono bloqueado (403 `TELEFONO_BLOQUEADO`).
6. Topes por teléfono (429 `DEMASIADAS_SOLICITUDES` por día y 409 `PEDIDOS_PENDIENTES`).
7. Tope de pendientes de la tienda (503 `TIENDA_SATURADA` con `Retry-After`).
8. Captcha Turnstile: 400 `CAPTCHA_INVALIDO`, 503 `CAPTCHA_NO_DISPONIBLE` si el servicio no responde en 3 segundos, y 503 `CAPTCHA_NO_CONFIGURADO` sin clave, salvo con el parámetro global `CAPTCHA_OBLIGATORIO` en falso.
9. Un semáforo por empresa (4 registros a la vez, 2 segundos de espera).

Las consultas públicas (catálogo, seguimiento, retorno del pago y cancelación) tienen un límite de `TIENDA_WEB_CONSULTAS_MINUTO` (120) por IP. Las fotos, el logo y los banners tienen el suyo, `TIENDA_WEB_IMAGENES_MINUTO` (600 por minuto e IP), que no gasta el de las consultas. Cada seguimiento con código descuenta un intento de `TIENDA_WEB_SEGUIMIENTO_HORA` (10 por IP y hora) antes de comparar, y el intento se devuelve si el código era correcto: una ráfaga en paralelo no compara más de 10 códigos. Estos límites, los del chat y `CAPTCHA_OBLIGATORIO` son parámetros globales protegidos: una empresa no los cambia (422 `PARAMETRO_PROTEGIDO`) y un valor propio guardado antes deja de aplicarse. Pasado un límite, la respuesta es 429 `DEMASIADAS_SOLICITUDES` con `Retry-After`. La IP se guarda solo como HMAC con `TIENDA_WEB_SAL`. Para la tienda (`/api/v1/tienda-web`, PEDIDOS):
- `GET`, `POST` y `DELETE /telefonos-bloqueados/{telefono}` gestionan los teléfonos bloqueados.
- `GET /rechazos` resume los rechazos de las últimas 24 horas por motivo, sin IPs. Cada noche se borran los de más de 30 días.

**Chat web.** Con el módulo `MESA_AYUDA` activo y el chat habilitado en su configuración, la tienda pública trae `chat: true` y el visitante puede escribir a la tienda desde `/api/v1/publico/tiendas/{slug}/chat`, con el mismo captcha, los mismos teléfonos bloqueados y sus propios límites por IP y por conversación. Las conversaciones llegan a la bandeja de la mesa de ayuda. Ver [Mesa de ayuda](#mesa-de-ayuda-módulo-mesa_ayuda).

| Variable | Uso |
|---|---|
| `ARCHIVOS_DIR` | Carpeta de fotos, logos y banners (por defecto, una carpeta temporal) |
| `TURNSTILE_SITE_KEY`, `TURNSTILE_SECRET` | Claves de Cloudflare Turnstile |
| `TIENDA_WEB_SAL` | Clave del HMAC de IPs y códigos de seguimiento |
| `TIENDA_WEB_URL_PUBLICA` | Base del enlace de seguimiento (por ejemplo, `https://tiendas.midominio.pe`) |
| `WHATSAPP_PLANTILLA_PEDIDO` | Plantilla aprobada del aviso de pedido nuevo (número, cliente, total) |

## Pagos en línea (módulo `PAGOS_EN_LINEA`)

El negocio conecta su propia cuenta de una pasarela de pago y la tienda web cobra en línea los pedidos del canal `WEB`. El dinero llega a la cuenta del negocio y la pasarela le descuenta su comisión. El estado de cada pago se confirma siempre consultando a la pasarela, así que un pedido no se entrega sin haberse cobrado. El módulo depende de `TIENDA_WEB` y viene en los planes PRUEBA y PRO. Sus permisos son `PAGOS_EN_LINEA:CONFIGURAR` (cuentas de pasarela), `PAGOS_EN_LINEA:VER` (cobros y conciliación) y `PAGOS_EN_LINEA:REEMBOLSAR`.

**Pasarelas** (catálogo de la plataforma).
- `GET /api/v1/plataforma/pasarelas` lista el catálogo y `PATCH /api/v1/plataforma/pasarelas/{codigo}/estado {activa}` (ADMIN) activa o desactiva una pasarela. Cada pasarela tiene sus medios (`TARJETA`, `YAPE`, `PAGO_EFECTIVO`…), sus modelos de cobro, sus modos y si admite reembolsos parciales.
- Una pasarela desactivada no acepta cobros nuevos, pero sus cobros en curso siguen recibiendo notificaciones y consultas.
- Modelos de cobro: `CUENTA_PROPIA` (el negocio cobra en su cuenta) y `PLATAFORMA` (reservado para una pasarela propia futura). Mientras ninguna pasarela activa admita `PLATAFORMA`, conectar con ese modelo da 422 `MODELO_NO_DISPONIBLE`.
- `SIMULADA` se comporta como una pasarela real: checkout alojado, notificaciones firmadas con HMAC-SHA256 en la cabecera `X-Firma-Simulada`, consulta y reembolsos. Su página de pago (`/api/v1/publico/pagos/cobros-simulados/{id}`) deja elegir aprobado, rechazado o sin respuesta. Solo admite el modo `PRUEBA` y cobra 4 % de comisión. La semilla la deja activa; en producción, desactívela salvo para demostraciones.

**Cuentas de pasarela** (`/api/v1/cuentas-pasarela`, CONFIGURAR).
- `GET /api/v1/pasarelas-pago` lista las pasarelas activas con las credenciales que pide cada una.
- `POST {pasarela, modelo?, modo: PRUEBA|PRODUCCION, credenciales: {...}, medios}` conecta una cuenta. Queda inactiva hasta verificarla. Los medios deben estar entre los que soporta la pasarela (400).
- `GET` y `GET /{cuentaId}` muestran cada credencial solo como `••••` más sus últimos 4 caracteres, más `urlNotificacion`, la dirección que se registra en la pasarela.
- `PUT /{cuentaId}/credenciales {credenciales}` reemplaza las credenciales con su valor completo. `PATCH /{cuentaId}/ambiente {modo, credenciales}` cambia el modo.
- `POST /{cuentaId}/verificacion` prueba las credenciales con la pasarela.
- `PATCH /{cuentaId}/estado {activa}` activa o desactiva la cuenta. Activar verifica las credenciales (422 `CREDENCIALES_INVALIDAS` con el mensaje de la pasarela). Una cuenta de `PRODUCCION` exige antes una verificación exitosa en `PRUEBA` de la misma pasarela (422 `PRUEBA_REQUERIDA`). Hay a lo sumo una cuenta activa por modo (409 `CUENTA_ACTIVA_EXISTENTE`).
- `DELETE /{cuentaId}` borra las credenciales y la da de baja. Si tiene cobros sin estado final, da 409 `COBROS_EN_CURSO`.
- Las credenciales se guardan cifradas con AES-256-GCM (`PAGOS_CLAVE_CIFRADO`) y no salen en ninguna respuesta, registro ni error. Sin la clave, las rutas de cuentas responden 503 `PAGOS_NO_CONFIGURADOS`.
- La tienda cobra con la cuenta activa de producción o, si no hay, con la de prueba, y la tienda pública indica cuándo los pagos son de prueba.

**Cobros y estados.** Un cobro nace `CREADO`. Pasa a `PENDIENTE` cuando el cliente inicia el pago, y luego a `APROBADO`, `RECHAZADO` (el cliente puede reintentar mientras no venza) o `EXPIRADO`. Si la pasarela informa un monto o una moneda distintos, queda `EN_REVISION`: el pedido no se da por pagado y el cobro aparece en la bandeja de avisos como fuente `COBRO_EN_LINEA`. Un reembolso lo lleva a `REEMBOLSADO` o `REEMBOLSADO_PARCIAL`. Cada cambio queda en el historial del cobro con su origen (`CREACION`, `NOTIFICACION`, `CONSULTA`, `RETORNO`, `PROCESO` o `REEMBOLSO`); un estado final no se repite en el historial.

**Notificaciones y consultas.**
- `POST /api/v1/publico/pagos/notificaciones/{token}` recibe las notificaciones de la pasarela. El token identifica la cuenta y la empresa. La firma se verifica antes de nada (401 `FIRMA_INVALIDA`; un token desconocido da 404). Responde enseguida y procesa después: consulta el estado a la pasarela sin confiar en el contenido de la notificación, así que una notificación repetida no repite efectos.
- Cuando el cliente vuelve de la pasarela, también se consulta el cobro.
- Cada minuto un proceso consulta los cobros `CREADO` o `PENDIENTE` sin cambios por más de 5 minutos y marca `EXPIRADO` los vencidos sin pago aprobado. Un pago aprobado después del vencimiento igual se registra.
- Las llamadas a la pasarela tienen un tiempo de espera de `app.pagos.tiempo-espera-segundos` (10). Si la pasarela no responde, 503 `PASARELA_NO_DISPONIBLE`.

**Pago de los pedidos web.** La tienda ofrece el pago en línea en el canal `WEB` con `pagoEnLinea: true` en su configuración, si hay una cuenta activa. El visitante paga con el medio `PAGO_EN_LINEA`.
- El pedido queda `ESPERANDO_PAGO`, con una reserva de stock que vence con el cobro (`minutosPago`, de 10 a 60, 30 por defecto) sea cual sea el modo de reserva, y con el uso del cupón apartado. La respuesta del registro trae `pago: {urlPago, venceEn, prueba}`. Si la pasarela no responde, no se crea ni el pedido ni la reserva (503).
- Un pedido `ESPERANDO_PAGO` no se confirma ni se ajusta. La pasarela devuelve al cliente a `GET /api/v1/publico/tiendas/{slug}/pedidos/{numero}/pago?codigo=`, que consulta el cobro y muestra el pedido con su pago. A la pasarela se le pregunta a lo sumo una vez cada 30 segundos por cobro; entre medio, la respuesta usa el estado conocido.
- Con el pago aprobado, el pedido pasa a `PAGADO`, su reserva pasa a `horasReserva` y la tienda recibe el aviso de pedido nuevo. Un pedido `PAGADO` sigue el ciclo de uno confirmado: listo, entrega y cancelación.
- Si el cobro expira, el pedido pasa a `EXPIRADO` y libera la reserva, el cupón y el cupo. Si después se aprueba el pago, se vuelve a reservar. Si el stock no alcanza, el pedido queda `PAGADO_SIN_STOCK` y aparece en la bandeja: la tienda lo entrega cuando tenga stock (`renovacion-reserva` lo vuelve a `PAGADO` con su reserva) o lo cancela con reembolso.
- Cancelar un pedido `PAGADO` o `PAGADO_SIN_STOCK`, también si ya se marcó `LISTO` (`POST /pedidos-web/{pedidoId}/cancelacion {motivo, referencia?}`) exige `PAGOS_EN_LINEA:REEMBOLSAR` (403) y reembolsa lo que queda del cobro. Si la pasarela rechaza el reembolso, el pedido no se cancela. Si no responde, tampoco: mientras el reembolso siga pendiente, cancelar, entregar o renovar la reserva responde 409 `REEMBOLSO_PENDIENTE`. Cuando se confirma, se vuelve a cancelar y ya no se pide otra devolución.
- La venta de la entrega lleva fijo un pago `PAGO_EN_LINEA` por el neto cobrado (cobrado menos reembolsado), con la referencia del cobro. Los `pagos` de la entrega solo cubren el saldo, si queda. Ese pago no pasa por la caja ni suma al efectivo.
- Una venta manual, un reporte diario o un cobro de cuentas por cobrar no aceptan `PAGO_EN_LINEA` (400). Anular la venta de un pedido pagado en línea no reembolsa el cobro: la respuesta trae un `aviso` de que el reembolso se hace aparte.

**Consulta, reembolsos y conciliación** (`/api/v1/cobros-en-linea`).
- `GET /{cobroId}` (VER) muestra el cobro con su historial y sus reembolsos.
- `POST /{cobroId}/reembolsos {monto?, motivo, referencia?}` (REEMBOLSAR) reembolsa un cobro aprobado, total (sin monto) o parcial. La suma no puede pasar de lo cobrado (422 `REEMBOLSO_EXCEDIDO` con `disponible`), y un cobro sin pago aprobado da 422 `COBRO_NO_REEMBOLSABLE`. Si la pasarela admite el reembolso, primero se anota como `PENDIENTE`, luego se le pide y al final se guarda su resultado; un rechazo queda registrado y responde 502 `REEMBOLSO_RECHAZADO`. Si no lo admite, es un reembolso manual que exige la `referencia` de la devolución.
- **Reembolso sin confirmar.** Si la pasarela no responde, el reembolso sigue `PENDIENTE` y responde 409 `REEMBOLSO_PENDIENTE` con `reembolsoId`: pudo haberlo hecho, así que no se vuelve a pedir. Un cobro tiene a lo sumo uno; mientras exista, otro reembolso responde lo mismo, y la cuenta no se puede eliminar ni cambiar de credenciales o ambiente, porque con ellas se consulta. Cada minuto un proceso pregunta a la pasarela por los pendientes de más de un minuto y los cierra. Si ella dice que no lo tiene, se cierra como rechazado recién a los 10 minutos.
- `POST /{cobroId}/reembolsos/{reembolsoId}/resolucion {devuelto, referencia?, motivo?}` (REEMBOLSAR) cierra a mano uno pendiente por más de 10 minutos: devuelto con la `referencia` de la operación, o no devuelto con el `motivo`. Antes pregunta a la pasarela: si dice que lo devolvió o que lo rechazó, vale eso (el rechazo responde 502 `REEMBOLSO_RECHAZADO`). Si no responde, «no devuelto» da 503 `PASARELA_NO_DISPONIBLE`. Queda quién lo cerró (`resueltoPor`). Desde los 10 minutos aparece en los avisos, fuente `COBRO_EN_LINEA`. Uno ya cerrado da 409 `REEMBOLSO_CERRADO`.
- `GET /conciliacion?desde&hasta&estado&pasarela&modo` (VER) lista los cobros del período con el pedido, el monto, la comisión, lo reembolsado y el neto, más los totales cobrado, reembolsado, comisión y neto (cobrado − reembolsado − comisión). Solo cuentan los cobros aprobados o reembolsados.

**Agregar una pasarela.**
1. Implementar `PasarelaPago` (paquete `pe.gestion.pagos.pasarelas`) como un bean de Spring: credenciales que pide, verificación, creación del cobro con checkout alojado, consulta, verificación de la firma de la notificación, reembolso y consulta de un reembolso. Lanzar `PasarelaNoDisponible` cuando la pasarela no responda o su respuesta no sea clara. El reembolso recibe una clave: enviarla como clave de idempotencia y usarla en la consulta. Si la pasarela no permite consultar, devolver `SIN_DEFINIR`: los pendientes se cerrarán a mano.
2. Agregar la fila al catálogo `plataforma.pasarela` con una migración de control: código, nombre, medios, modelos, modos y si admite reembolsos parciales.
3. `RegistroPasarelas` la encuentra por su código. Nada de la tienda cambia.

| Variable | Uso |
|---|---|
| `PAGOS_CLAVE_CIFRADO` | Clave AES-256 en Base64 (32 bytes) con la que se cifran las credenciales de las cuentas. Sin ella, las cuentas no se pueden usar |
| `PAGOS_URL_PUBLICA` | Base pública del backend para las direcciones de notificación y de pago simulado (por defecto `http://localhost:8080`) |

## Mesa de ayuda (módulo `MESA_AYUDA`)

La tienda atiende a sus clientes por WhatsApp y por el chat de su tienda web desde una sola bandeja. Cada conversación es un caso: se toma, se responde y se resuelve. Los problemas que necesitan seguimiento se registran como tickets, con plazos según su prioridad. El módulo depende de `VENTAS` y viene en los planes PRUEBA y PRO. Sus permisos son `MESA_AYUDA:CONFIGURAR` (canales, horario, mensajes automáticos, etiquetas, respuestas rápidas y plantillas), `MESA_AYUDA:ATENDER` (bandeja y tickets) y `MESA_AYUDA:SUPERVISAR` (todas las conversaciones, reasignar, anonimizar y métricas).

**Conectar el WhatsApp del negocio** (`/api/v1/mesa-ayuda/canales`, CONFIGURAR). El negocio usa su propia cuenta de WhatsApp Business Platform (Cloud API) y un número dedicado: un número registrado en la API deja de funcionar en la app de WhatsApp del teléfono.
1. En Meta for Developers, crear una app de tipo Business, agregar el producto WhatsApp y registrar el número.
2. Crear un usuario del sistema en el Business Manager y generar un **token permanente** con los permisos `whatsapp_business_messaging` y `whatsapp_business_management`. Los tokens temporales de la consola vencen en 24 horas.
3. `POST /canales {nombre, credenciales: {phoneNumberId, accessToken, appSecret}}` crea el canal `WHATSAPP` inactivo. La respuesta trae `urlWebhook` y `tokenVerificacion`. Las credenciales se guardan cifradas con AES-256-GCM (`MESA_AYUDA_CLAVE_CIFRADO`) y se muestran solo como `••••` más sus últimos 4 caracteres; el token de verificación se muestra completo porque se copia en Meta.
4. En la configuración del webhook de la app, pegar `urlWebhook` y `tokenVerificacion`, y suscribir el campo `messages`. Meta verifica la dirección con `GET /api/v1/publico/mesa-ayuda/whatsapp/{token}` (403 `VERIFICACION_INVALIDA` si el token no coincide).
5. `POST /canales/{canalId}/verificacion` prueba las credenciales con Meta y `PATCH /canales/{canalId}/estado {activo}` activa el canal; activar también verifica (422 `CREDENCIALES_INVALIDAS`). `PUT /canales/{canalId}/credenciales` las reemplaza. Hay a lo sumo un canal activo por tipo (409 `CANAL_ACTIVO_EXISTENTE`). El canal `CHAT_WEB` existe siempre, no tiene credenciales ni se configura aquí (422 `CANAL_NO_CONFIGURABLE`).
- Cada notificación de Meta se acepta solo con la firma `X-Hub-Signature-256` válida (401 `FIRMA_INVALIDA`). Un mensaje repetido no se registra dos veces. Un canal inactivo responde 200 y descarta el contenido.
- **Ventana de 24 horas.** WhatsApp solo permite texto libre hasta 24 horas después del último mensaje del cliente. Fuera de la ventana solo se envían plantillas aprobadas en Meta (422 `VENTANA_CERRADA`), registradas con `POST /plantillas {nombre, idioma, parametros, descripcion}` y activadas con `PATCH /plantillas/{plantillaId}/estado`.
- El estado de cada mensaje enviado avanza `PENDIENTE` → `ENVIADO` → `ENTREGADO` → `LEIDO` según lo que informa Meta, nunca hacia atrás. Un envío rechazado queda `FALLIDO` con el motivo y se reintenta con `POST /conversaciones/{id}/mensajes/{mensajeId}/reintento`.

**Bandeja** (`/api/v1/mesa-ayuda/conversaciones`, ATENDER o SUPERVISAR).
- `GET ?estado&canal&asignadoA&sinAsignar&etiquetaId&texto&cambiosDesde` lista hasta 100 conversaciones: primero las `ABIERTA` que más tiempo llevan esperando respuesta. Por defecto no muestra las resueltas (`estado=TODAS` las incluye). Un agente ve las sin asignar y las suyas; un supervisor ve todas. La respuesta trae `hasta`, que se pasa como `cambiosDesde` en la siguiente consulta para traer solo lo que cambió, y `minutosEspera`: desde cuántos minutos sin respuesta la pantalla destaca una conversación.
- Estados: `ABIERTA` (el cliente espera respuesta), `PENDIENTE` (se le respondió) y `RESUELTA`. Un mensaje nuevo del cliente reabre una conversación pendiente; después de resuelta, abre una nueva. `PATCH /{id}/estado {estado}`; una conversación resuelta no cambia de estado (409 `CONVERSACION_RESUELTA`).
- **Asignación.** `POST /{id}/asignacion {usuarioId?}`: sin usuario, el agente la toma; si otro la tomó antes, 409 `CONVERSACION_ASIGNADA`. Reasignar exige SUPERVISAR. Responder una conversación ajena da 403 `CONVERSACION_DE_OTRO_USUARIO`. Cada cambio queda en el historial.
- `GET /{id}` muestra los mensajes, las notas internas, el historial, las etiquetas y los tickets. `POST /{id}/mensajes` responde con `{texto}`, `{respuestaRapida}` o `{plantilla, idioma, parametros}`. Las respuestas rápidas (`/respuestas-rapidas {atajo, texto}`) admiten las variables `{nombre}`, `{pedido}` y `{tienda}`; una variable sin valor da 422 `VARIABLE_SIN_VALOR`.
- **Adjuntos.** `POST /{id}/mensajes` en multipart (`archivo` y `leyenda`) envía JPEG o PNG de hasta 5 MB o PDF de hasta 10 MB; el tipo se detecta por el contenido. Los adjuntos que llegan se descargan de Meta en segundo plano (hasta 16 MB) y se abren con `GET /adjuntos/{adjuntoId}`.
- `POST /{id}/notas {texto}` agrega una nota interna que el cliente no ve. `PUT` y `DELETE /{id}/etiquetas/{etiquetaId}` etiquetan; las etiquetas se configuran en `/etiquetas`.
- **Ficha del contacto.** `GET /contactos/{contactoId}` muestra el cliente vinculado con su saldo por cobrar y sus últimas ventas, sus conversaciones, sus tickets y, con `TIENDA_WEB` activo, sus pedidos web. Un contacto nuevo se vincula solo si su teléfono coincide con un único cliente; si no, la ficha sugiere los clientes posibles. `PUT /contactos/{contactoId}/cliente {clienteId}` vincula uno existente, o crea uno con `{tipoDocumento, numeroDocumento, nombre}`. Un mensaje que menciona un pedido (`WEB-000123`) lo vincula a la conversación.
- **Anonimización** (SUPERVISAR). `POST /contactos/{contactoId}/anonimizacion` borra el nombre, el teléfono, el texto de los mensajes y los adjuntos del contacto, y lo desvincula del cliente. Las métricas no cambian.

**Horario y mensajes automáticos** (`/api/v1/mesa-ayuda`, CONFIGURAR).
- `GET` y `PATCH /configuracion {mensajeBienvenida, mensajeFuera, diasCierre, chatHabilitado, chatSaludo, sla, minutosEspera}`. `minutosEspera` va de 1 a 1440, con 30 de inicio, y no genera avisos. `PUT /horario {tramos: [{dia, desde, hasta}]}` (día 1 = lunes, hora de Lima). Sin horario, la tienda se considera siempre abierta.
- El mensaje de bienvenida se envía al primer mensaje de un contacto nuevo. El mensaje fuera de horario se envía como máximo una vez cada 12 horas por conversación. Ninguno se envía por WhatsApp con la ventana cerrada, y ninguno cuenta como primera respuesta.
- Un proceso cada minuto resuelve las conversaciones pendientes sin mensajes del cliente en `diasCierre` días (3 por defecto), actualiza los plazos de los tickets y reintenta las descargas de adjuntos pendientes.

**Chat web.** Con `chatHabilitado` y la tienda publicada, la tienda pública trae `chat: true` y el visitante conversa sin cuenta:
- `POST /api/v1/publico/tiendas/{slug}/chat {nombre, telefono?, texto, captcha, sitioWeb}` con la cabecera `Idempotency-Key` inicia la conversación y devuelve un `token`, que se guarda solo como hash. Con el teléfono, el contacto es el mismo que escribe por WhatsApp.
- Repetir la `Idempotency-Key` del inicio devuelve la misma conversación con un `token` nuevo, y el anterior deja de servir, solo al visitante que la creó: dentro de los 10 minutos, desde la misma IP y con el mismo nombre, teléfono y primer mensaje (se guarda solo un hash de esos datos). Si no, 409 `CONFLICTO` sin historial ni token. **El cliente de la tienda web debe generar la clave con un generador aleatorio seguro, nueva en cada inicio**, nunca con datos del visitante ni con la fecha (cambio `atar-chat-web-al-visitante`).
- `POST /chat/mensajes {texto}` y `GET /chat/mensajes?despuesDe=` con la cabecera `X-Chat-Token` envían y leen los mensajes, sin notas internas ni nombres de agentes. Leer marca como `LEIDO` lo que la tienda envió. Un token inválido o sin actividad en 30 días da 404 `CHAT_NO_ENCONTRADO`; con el chat deshabilitado, 404 `CHAT_NO_DISPONIBLE`.
- Protección: captcha (400 `CAPTCHA_INVALIDO`), campo trampa, teléfonos bloqueados de la tienda web (403 `TELEFONO_BLOQUEADO`) y límites con 429 `DEMASIADAS_SOLICITUDES`: `TIENDA_WEB_CHATS_HORA` (5 chats nuevos por hora, tienda e IP), `TIENDA_WEB_CHAT_MENSAJES_MINUTO` (30 por IP) y `TIENDA_WEB_CHAT_CONVERSACION_MINUTO` (10 por conversación).

**Tickets** (`/api/v1/tickets`, ATENDER o SUPERVISAR).
- `POST {asunto, descripcion, contactoId | conversacionId, categoria, prioridad, responsableId}` crea el ticket `TK-000001`. Las categorías son la lista `CATEGORIA_TICKET` (`CONSULTA`, `RECLAMO`, `CAMBIO`, `GARANTIA`…, editable en `/api/v1/listas`); las prioridades, `BAJA`, `MEDIA`, `ALTA` y `URGENTE`.
- Estados: `NUEVO`, `EN_PROCESO`, `EN_ESPERA`, `RESUELTO` (exige `solucion`) y `CERRADO`. `PATCH /{ticketId}/estado {estado, solucion?}`; un ticket cerrado no cambia (409 `TICKET_CERRADO`) y un salto no permitido da 409 `TRANSICION_INVALIDA`. Un ticket resuelto se cierra solo a los 7 días.
- **Plazos (SLA).** Cada prioridad tiene un plazo de primera respuesta y uno de resolución (por defecto 1 y 8 horas para `URGENTE`, 4 y 24 para `ALTA`, 8 y 72 para `MEDIA`, 24 y 168 para `BAJA`), configurables en `sla`. El tiempo `EN_ESPERA` del cliente no cuenta para la resolución. La primera respuesta es el primer mensaje no automático de un agente en la conversación vinculada al ticket o el primer paso del ticket a `EN_PROCESO`, lo que ocurra antes; los comentarios son internos y no cuentan. Cada ticket indica si cumplió cada plazo; un plazo vencido queda incumplido aunque luego se resuelva.
- `PATCH /{ticketId} {prioridad, responsableId, categoria}` (cambiar la prioridad recalcula los plazos) y `POST /{ticketId}/comentarios {texto}`. Todo queda en el historial con el usuario y la fecha.
- `GET ?estado&categoria&prioridad&responsableId&contactoId&vencidos&mios&texto` lista los tickets, primero los vencidos. Los tickets abiertos con la resolución vencida aparecen en la bandeja de avisos como fuente `TICKET_ATENCION`.

**Casos por responsable** (cambio `limitar-casos-por-responsable`, #28). **Cambio incompatible:** los tickets siguen la regla de las conversaciones.
- Con solo ATENDER, la lista trae los tickets propios y los que no tienen responsable; con SUPERVISAR, todos. Filtrar por otro responsable devuelve una lista vacía. Haber creado un ticket no da acceso si su responsable es otra persona.
- Abrir, comentar o cambiar por su id el ticket de otra persona responde 403 `TICKET_DE_OTRO_USUARIO` sin cambiar nada. La ficha del contacto y el detalle de una conversación muestran solo los tickets que el usuario puede ver.
- Quien puede cambiar un ticket puede tomarlo, pasarlo a otra persona que atienda o dejarlo libre (`sinResponsable: true`), sin SUPERVISAR. La respuesta trae el ticket por última vez y el historial registra quién lo pasó. Si dos personas toman a la vez un ticket libre, una se lo queda y la otra recibe 403 `TICKET_DE_OTRO_USUARIO`.
- Crear un ticket desde la conversación de otra persona responde 403 `CONVERSACION_DE_OTRO_USUARIO`, sin datos del contacto.
- El aviso de un ticket vencido llega a su responsable y a quien supervisa; el de uno libre, a todos los que atienden. Lo mismo vale para el contador, los totales y el resumen diario. Si el ticket cambia de responsable, su aviso cambia de bandeja en la siguiente sincronización.

**Métricas** (`GET /api/v1/mesa-ayuda/metricas?desde&hasta&canal&usuarioId&categoria&prioridad&responsableId`, SUPERVISAR). Por defecto, los últimos 30 días (hasta 366). Conversaciones recibidas y resueltas, cierres automáticos, tiempo de primera respuesta y de resolución (promedio y mediana en minutos, sin mensajes automáticos) y porcentaje fuera de horario; mensajes entrantes, salientes y automáticos; tickets creados, resueltos, abiertos al final y cumplimiento de cada plazo; y el volumen de mensajes por día de la semana y hora de Lima.

| Variable | Uso |
|---|---|
| `MESA_AYUDA_CLAVE_CIFRADO` | Clave AES-256 en Base64 (32 bytes) con la que se cifran las credenciales de los canales. Sin ella, no se pueden conectar canales de WhatsApp |
| `MESA_AYUDA_URL_PUBLICA` | Base pública del backend para la dirección del webhook (por defecto `http://localhost:8080`) |

## Facturación electrónica (módulo `FACTURACION`)

El módulo `FACTURACION` depende de `VENTAS`. Emite boletas, facturas y notas de crédito electrónicas a través de un proveedor OSE/PSE, con la cuenta de la propia empresa. Sus permisos son `FACTURACION:CONFIGURAR` (cuenta, series y establecimientos), `FACTURACION:EMITIR` y `FACTURACION:CONSULTAR`. Sin el módulo activo, sus rutas responden 403 `MODULO_SIN_ACCESO`.

**Clave de cifrado.** Las credenciales del proveedor se cifran con `FACTURACION_CLAVE_CIFRADO` (`app.facturacion.clave-cifrado`, 32 bytes en base64). Sin ella, las rutas de la cuenta responden 503 `FACTURACION_NO_CONFIGURADA` y no se emite. La columna cifrada no entra en la exportación de datos y la auditoría solo dice qué credencial cambió. Las llamadas al proveedor esperan hasta `app.facturacion.tiempo-espera-segundos` (20 por defecto).

**Proveedores.** El catálogo vive en la base de control: código, nombre, credenciales que pide, modos (`PRUEBA`, `PRODUCCION`), si espera el resumen diario de la plataforma y si está activo. Los operadores lo ven en `GET /api/v1/plataforma/proveedores-facturacion` y un ADMIN lo activa o desactiva con `PATCH /api/v1/plataforma/proveedores-facturacion/{codigo}/estado {activo}`. Un proveedor desactivado no acepta cuentas ni comprobantes nuevos (422 `PROVEEDOR_NO_DISPONIBLE`), pero lo ya enviado con él se sigue consultando.

**Proveedor `SIMULADO`.** Solo modo `PRUEBA`, sin validez ante SUNAT; viene activo para desarrollo y demostraciones, y en producción un ADMIN lo desactiva. Pide `usuario` (cualquiera) y una `clave` que empiece por `pse_test_`. Decide por el nombre del cliente: "RECHAZAR…" rechaza con el código 2800, "OBSERVAR…" acepta con una observación, "SIN RESPUESTA…" no responde y cualquier otro acepta. Sus boletas viajan en el resumen diario. Resúmenes y bajas responden con un ticket que da su resultado desde la segunda consulta. Los tickets se guardan en memoria y se pierden al reiniciar (un ticket desconocido responde rechazado, código 0127).

**Cuenta del proveedor** (`/api/v1/facturacion`, permiso `FACTURACION:CONFIGURAR`):
- `GET /proveedores`: proveedores disponibles con sus credenciales y modos. `GET /cuentas` y `GET /cuentas/{cuentaId}` muestran cada credencial como "••••" y sus últimos 4 caracteres.
- `POST /cuentas {proveedor, modo, credenciales}` conecta una cuenta, que queda inactiva (422 `MODO_NO_DISPONIBLE` si el proveedor no admite el modo). `POST /cuentas/{cuentaId}/verificacion` la verifica con el proveedor: 422 `CREDENCIALES_INVALIDAS` con su mensaje, 503 `PROVEEDOR_NO_DISPONIBLE` si no responde.
- `PUT /cuentas/{cuentaId}/estado {activa}`: activar verifica antes y admite una cuenta activa por modo (409 `CUENTA_ACTIVA_EXISTENTE`). En `PRODUCCION` exige una verificación exitosa en `PRUEBA` con el mismo proveedor (422 `PRUEBA_PENDIENTE`) y el RUC de la empresa verificado (422 `RUC_NO_VERIFICADO`). Desactivar impide emitir con ella; lo pendiente se sigue enviando.
- `PUT /cuentas/{cuentaId}/credenciales {credenciales}` reemplaza con los valores completos, verificados antes de guardarse. `DELETE /cuentas/{cuentaId}` borra las credenciales; responde 409 `COMPROBANTES_EN_CURSO` mientras tenga comprobantes, resúmenes o bajas `PENDIENTE` o `ENVIADO`.
- Se emite con la cuenta activa de producción o, si no hay, con la de prueba; esos comprobantes quedan marcados como de prueba.

**Series y establecimientos** (mismo permiso):
- `POST /series {sedeId, tipo, serie, inicio?}`: `tipo` es `BOLETA`, `FACTURA`, `NOTA_CREDITO_BOLETA` o `NOTA_CREDITO_FACTURA`. La serie empieza con `B` (boletas y sus notas) o `F` (facturas y sus notas) y sigue con tres letras o dígitos; es única en la empresa (409 `SERIE_DUPLICADA`). `inicio` continúa una numeración anterior: F001 con inicio 1532 emite primero F001-1532.
- Una sede tiene una sola serie activa por tipo: crear o activar otra responde 409 `SERIE_ACTIVA_EXISTE`. `PUT /series/{serieId} {activa?, tipo?, sedeId?}` y `DELETE /series/{serieId}` cambian tipo o sede, o borran, solo sin comprobantes; con comprobantes responden 409 `SERIE_EN_USO` y la serie solo se desactiva.
- `GET /sedes` y `PUT /sedes/{sedeId}/establecimiento {codigoEstablecimiento}`: código de establecimiento SUNAT de 4 dígitos. La sede principal usa `0000` (domicilio fiscal) mientras no se configure otro.
- El número se toma con la serie bloqueada en la transacción de la venta: no hay huecos ni duplicados, y el número de una venta revertida se reutiliza.

**Forma de emisión.** El parámetro `EMISION_COMPROBANTES` (empresa o sede; `PUT /api/v1/parametros/EMISION_COMPROBANTES {valor, sedeId?}`) vale `CADA_VENTA` (por defecto) o `A_PEDIDO`. En `CADA_VENTA` una venta sin `comprobante` lleva boleta y pedir `NINGUNO` responde 422 `COMPROBANTE_REQUERIDO`. En `A_PEDIDO` la venta sin `comprobante` (o con `NINGUNO`) queda sin comprobante y puede pedirlo después.

**Comprobante de la venta.** Al confirmar una venta (de mostrador o la entrega de un pedido web) facturación numera su comprobante en la misma transacción, con la serie activa de la sede para el tipo y el siguiente número (fila de la serie bloqueada: sin huecos ni repetidos). Queda `PENDIENTE` y se envía al proveedor después del commit, en otro hilo: la venta no espera al proveedor ni falla por él. Reglas que rechazan la venta entera: factura sin un cliente con RUC de 11 dígitos (422 `CLIENTE_SIN_RUC`), boleta de más de S/ 700.00 sin comprador identificado con DNI, RUC, carné o pasaporte (422 `COMPRADOR_REQUERIDO`) y factura de una empresa cuyo régimen vigente en la fecha es NRUS (422 `FACTURA_NO_PERMITIDA`; sin régimen configurado se permite). Sin cliente, la boleta sale a "Clientes varios". Sin el módulo `FACTURACION` activo, o mientras la empresa no haya conectado nunca una cuenta del proveedor, la facturación no interviene: no aplica estas reglas, no deja ventas por emitir y la venta se registra sin comprobante. Desde la primera cuenta conectada (aunque después se elimine) rige todo lo de esta sección.

**Ventas por emitir.** Si la empresa no tiene una cuenta activa (o falta `FACTURACION_CLAVE_CIFRADO`), o la sede no tiene serie activa del tipo o código de establecimiento, la venta se registra sin comprobante y queda en las ventas por emitir (motivo `SIN_CUENTA` o `SIN_SERIE`). También vuelve a la lista la venta cuyo comprobante queda rechazado (`RECHAZADO`).

**Emitir después desde la venta.** `POST /api/v1/ventas/{ventaId}/comprobante {tipo: BOLETA|FACTURA}` (`FACTURACION:EMITIR`): para una venta por emitir, con su comprobante rechazado o dado de baja, o sin comprobante en `A_PEDIDO`. Mismas reglas; la fecha de emisión es la de la venta y debe estar dentro del plazo de envío (422 `FUERA_DE_PLAZO`). 409 `COMPROBANTE_VIGENTE` si ya tiene uno válido, 409 `VENTA_ANULADA`, 404 si la venta no existe o es de otra sede, 422 `SIN_CUENTA` o `SIN_SERIE`. Un rechazado conserva su número y sigue en la lista; el nuevo toma el siguiente.

**Importes.** Los precios incluyen IGV. Cada línea lleva su importe final (descuento de línea y cupón o descuento global repartido; el envío es una línea de servicio gravada con unidad `ZZ`) y la afectación de su producto. Gravada: valor = importe / (1 + `TASA_IGV`) redondeado a 2 decimales e IGV = importe − valor (código 10); exonerada (20) o inafecta (30): valor = importe e IGV 0. La tasa vigente al emitir y la afectación quedan guardadas en el comprobante. Totales por afectación, IGV y total son sumas de las líneas y el total es igual al de la venta. La unidad SUNAT sale del `codigoSunat` de la unidad del producto (`NIU` por defecto). Una factura con parte a cuenta sale al crédito por lo pendiente, con una cuota que vence en la fecha del documento por cobrar; lo demás (y toda boleta) es al contado.

**Emisión manual.** `POST /api/v1/comprobantes` (`FACTURACION:EMITIR`): `{sedeId, tipo: BOLETA|FACTURA, fecha?, cliente?: {tipoDocumento: DNI|RUC|CE|PASAPORTE, numeroDocumento, nombre, clienteId?}, lineas: [{descripcion, productoId?, codigo?, unidad?, cantidad, precio, afectacion?}]}`. Con `productoId` se toman del catálogo el código, la descripción, la unidad y la afectación que no vengan en la línea; `unidad` es un código de `UNIDAD_MEDIDA` o un código SUNAT; `precio` es el unitario con IGV (hasta 6 decimales); la afectación es `GRAVADO` si no se indica. La cantidad llega hasta 99 999 999 999.999, el precio hasta 999 999 999 999.99 y el importe de la línea no puede superar ese mismo tope (400 `VALIDACION`). La fecha (hoy por defecto) no puede ser futura (400 `VALIDACION`) ni estar fuera del plazo de envío (422 `FUERA_DE_PLAZO`). Mismas reglas e importes que una venta. No mueve stock, caja, cuentas por cobrar ni los reportes de ventas (sirve a una tienda en modo `REPORTE_DIARIO`). Auditoría `FACTURACION.COMPROBANTE_EMITIDO` (también al emitir desde una venta).

**Estados y envío.** `PENDIENTE` → `ACEPTADO` / `ACEPTADO_CON_OBSERVACIONES` (con observaciones, hash, XML, constancia y PDF) o `RECHAZADO` (final, con el código y el mensaje del proveedor) o `ENVIADO` (el proveedor recibió el comprobante y responderá por su ticket). Cada cambio y cada intento fallido queda en el historial del comprobante. Si el proveedor no responde, sigue `PENDIENTE`, suma el intento y se reintenta solo con espera creciente (1, 2, 4… minutos, hasta 60). Se envía con la cuenta con la que se emitió mientras exista y su proveedor esté disponible; si no, con la cuenta para emitir del mismo modo (un comprobante de prueba nunca sale por producción). Las boletas y sus notas esperan el resumen diario si el proveedor lo pide; con un proveedor sin resumen se envían una por una. Una nota de crédito espera a que su comprobante quede aceptado. Los archivos del proveedor se guardan en la carpeta privada de la empresa (`<empresa>/facturacion/{xml,cdr,pdf}/<uuid>.<xml|pdf>`), que entra en los respaldos.

**Proceso programado.** Con `app.facturacion.programado` (por defecto `true`) corre cada minuto (hora de Lima) para cada empresa activa: envía los `PENDIENTE` que toca, marca *fuera de plazo* los no aceptados cuya fecha de emisión más `PLAZO_ENVIO_COMPROBANTES_DIAS` ya pasó (se siguen intentando) y consulta tickets y arma el resumen diario. Una empresa con error no detiene a las demás.

**Reenvío.** `POST /api/v1/comprobantes/{id}/reenvio` (`FACTURACION:EMITIR`): reintenta ya un comprobante `PENDIENTE` (409 `COMPROBANTE_NO_PENDIENTE` en otro estado; 404 si es de otra sede). Auditoría `FACTURACION.COMPROBANTE_REENVIADO`.

**Avisos.** Con el módulo activo, la bandeja muestra avisos `COMPROBANTE` a quien tiene `FACTURACION:EMITIR` (y `NOTIFICACIONES:VER`), por sede: comprobantes rechazados (hasta que su venta tenga otro comprobante vigente), comprobantes sin aceptar a los que les queda un día o menos del plazo de envío o que ya lo pasaron, resúmenes diarios rechazados (de toda la empresa) y ventas por emitir. Cada aviso lleva el cliente, el monto y vence al terminar el plazo de envío.

**Configuración.** `app.facturacion.procesamiento-sincrono` (`false`; las pruebas lo ponen en `true`) hace el primer envío en el mismo hilo después del commit.

**Resumen diario.** Con un proveedor que espera el resumen de la plataforma (el `SIMULADO` lo espera), las boletas y las notas de crédito de boleta no se envían una por una: viajan en el resumen diario. Desde las 06:00 de Lima el proceso programado arma y envía el resumen de lo emitido hasta el día anterior: uno por fecha de emisión (y por cuenta), con las boletas y notas `PENDIENTE` (condición `ADICIONAR`; una nota solo con su boleta ya aceptada, si no va en un resumen posterior) y las boletas con una baja pendiente (condición `ANULAR`). Corre una vez al día: si a esa hora el proceso estaba detenido, lo hace en cuanto vuelve. Identificador `RC-AAAAMMDD-n` (fecha del armado y correlativo de ese día). El proveedor responde con un ticket: el resumen queda `ENVIADO` (y sus comprobantes `ENVIADO`) y el ticket se consulta cada ciclo con espera creciente. Aceptado: sus boletas y notas quedan `ACEPTADO` y las boletas dadas de baja, `ANULADO`. Rechazado: sus comprobantes y bajas vuelven a `PENDIENTE` (con un evento y el aviso del resumen rechazado en la bandeja) y van en el resumen del día siguiente. Si el proveedor no responde, el resumen sigue `PENDIENTE` y se reintenta (1, 2, 4… minutos, hasta 60).
- `POST /api/v1/facturacion/resumenes {fecha}` (`FACTURACION:EMITIR`): arma y envía ya el resumen de esa fecha de emisión. Como lleva las boletas de toda la empresa, solo lo envía un usuario con acceso a todas las sedes (403 `SEDE_NO_PERMITIDA`). Fecha futura o sin fecha: 400 `VALIDACION`; nada que resumir: 422 `RESUMEN_SIN_COMPROBANTES`. Devuelve los resúmenes armados.
- `GET /api/v1/facturacion/resumenes?desde=&hasta=&pagina=&tamano=` (`FACTURACION:CONSULTAR`): resúmenes del más reciente al más antiguo con su estado, ticket, respuesta y cantidad de comprobantes (`comprobantes`) y de bajas (`anulaciones`).

**Baja.** `POST /api/v1/comprobantes/{id}/baja {motivo}` (`FACTURACION:EMITIR`; motivo obligatorio, hasta 250 caracteres). Solo un comprobante `ACEPTADO` o `ACEPTADO_CON_OBSERVACIONES`, sin notas de crédito aceptadas ni en curso, y hasta `PLAZO_BAJA_COMPROBANTES_DIAS` (7 por defecto) días desde su fecha de emisión; si no, 422 `BAJA_NO_PERMITIDA` (se corrige con una nota de crédito). Una baja en curso o aceptada por comprobante: 409 `BAJA_EN_CURSO`. Una factura se da de baja por comunicación de baja (`RA-AAAAMMDD-n`), que se envía en el acto y responde con un ticket que consulta el proceso programado; una boleta con un proveedor que espera el resumen queda `PENDIENTE` y va en el siguiente resumen (condición `ANULAR`); con otro proveedor, también por comunicación de baja. Baja aceptada: el comprobante queda `ANULADO` y su venta sigue vigente y vuelve a las ventas por emitir (motivo `BAJA`) para emitirle otro comprobante (`POST /api/v1/ventas/{id}/comprobante`); la baja nunca anula la venta. Baja rechazada: el comprobante sigue aceptado y se puede pedir otra. Cada paso queda en el historial del comprobante. Auditoría `FACTURACION.BAJA_SOLICITADA`.

**Notas de crédito.** Al anular una venta con una boleta o factura vigente (`PENDIENTE`, `ENVIADO` o aceptada) se emite su nota de crédito por anulación de la operación (catálogo 09, código 01), con la serie activa de notas de su sede para el tipo (`NOTA_CREDITO_BOLETA` o `NOTA_CREDITO_FACTURA`), el mismo cliente, las líneas y la tasa del comprobante, referida a él. Si hubo devoluciones con nota, cubre lo que queda. Con el comprobante rechazado o dado de baja no hay nota, y la venta sale de las ventas por emitir. Al registrar una devolución parcial de una venta con comprobante vigente se emite la nota por devolución por ítem (código 07) con las líneas y cantidades devueltas y sus importes netos, con la afectación y la tasa del comprobante. Sin comprobante no hay nota. Una nota se envía solo cuando su comprobante queda aceptado (la de una boleta, en el resumen diario); si su comprobante queda rechazado o dado de baja, la nota pendiente queda `ANULADO` con un evento.
- Una venta con comprobante no se anula ni se devuelve sin su nota: sin serie de notas de crédito activa en la sede responde 422 `SIN_SERIE_NOTA_CREDITO` y la anulación o la devolución no se registra.
- Las notas de un comprobante no suman más que su total: 422 `NOTA_EXCEDE_COMPROBANTE`, y la devolución no se registra.

**Tickets de comprobantes.** Un comprobante que el proveedor recibió con un ticket (`ENVIADO`) se consulta cada ciclo, con espera creciente, hasta su resultado.

**Consulta** (`FACTURACION:CONSULTAR`, módulo `FACTURACION`). Un usuario sin acceso a todas las sedes solo ve los comprobantes y ventas por emitir de sus sedes: el comprobante de otra sede responde 404 (igual que uno inexistente) y pedir `sedeId` de otra sede, 403 `SEDE_NO_PERMITIDA`.
- `GET /api/v1/comprobantes`: paginada (`pagina` desde 0, `tamano` 1 a 100, 50 por defecto; respuesta `{contenido, total, pagina, tamano}`), del más reciente al más antiguo por fecha de emisión. Filtros: `desde` y `hasta` (fecha de emisión, inclusive), `sedeId`, `tipo` (`BOLETA`, `FACTURA`, `NOTA_CREDITO`), `serie`, `numero`, `estado`, `cliente` (contiene, sin distinguir mayúsculas, en el nombre o el número de documento) y `ventaId`. Un tipo o estado desconocido, fechas invertidas o una página fuera de rango responden 400 `VALIDACION`. Cada fila trae la sede, el cliente, el IGV, el total, el estado, si es de prueba o está fuera de plazo y, en una nota de crédito, la serie-número de su comprobante (`referencia`).
- `GET /api/v1/comprobantes/por-emitir?sedeId=`: ventas sin comprobante vigente (motivo `SIN_CUENTA`, `SIN_SERIE`, `RECHAZADO` o `BAJA`), paginadas igual, de la más antigua a la más reciente, con el comprobante pedido, el total, el cliente, `vencimientoEnvio` (último día del plazo de envío) y `dentroDelPlazo`.
- `GET /api/v1/comprobantes/{id}`: emisor (RUC, razón social, sede con su dirección y código de establecimiento), cliente, líneas (unidad SUNAT, precio con y sin IGV, afectación, valor, IGV, importe), importes por afectación con la tasa del IGV, forma de pago con lo pendiente y las cuotas, referencia de una nota de crédito (comprobante y motivo) y las notas emitidas sobre el comprobante, venta, `prueba`, `fueraDePlazo`, historial de estados (del más antiguo al más reciente), respuesta del proveedor (código, mensaje, observaciones, intentos), `hash`, `qr` y los archivos disponibles (`archivos.xml`, `cdr`, `pdf`).
- **Texto del QR** (formato de SUNAT): `RUC|tipo|serie|número|IGV|total|fecha AAAA-MM-DD|tipo de documento del cliente|número de documento|hash`, por ejemplo `20123456789|03|B001|42|18.00|118.00|2027-03-05|1|40111222|<hash>`. Un cliente sin documento va como `0|-`. Sin hash del proveedor no hay QR (`qr` nulo).

**Descargas** (`FACTURACION:CONSULTAR`): `GET /api/v1/comprobantes/{id}/xml` (XML firmado), `/cdr` (constancia de recepción) y `/pdf`. Se responde el archivo que entregó el proveedor como adjunto, con nombre `<RUC>-<tipo>-<serie>-<número>.xml|pdf` (la constancia con `R-` delante, como la nombra SUNAT). 404 si el comprobante es de otra sede, si el proveedor no entregó ese archivo (por ejemplo, el PDF de un rechazado o cualquier archivo de un comprobante pendiente) o si ya no está en el almacén. Los archivos están en la carpeta privada de la empresa y entran en sus respaldos.

**Registro de ventas del mes** (`FACTURACION:CONSULTAR`): `GET /api/v1/comprobantes/registro-ventas?periodo=AAAA-MM[&sedeId=]` descarga un CSV (UTF-8 con BOM, fórmulas neutralizadas) `registro-ventas-<RUC>-<AAAA-MM>.csv` con una fila por comprobante emitido en el mes (por su fecha de emisión), de las sedes del usuario, ordenado por fecha, tipo, serie y número. Columnas: `fecha, tipo, serie, numero, tipo_doc_cliente, num_doc_cliente, cliente, gravadas, exoneradas, inafectas, igv, total, estado, referencia`. Como en el registro de ventas de SUNAT: `tipo` es el código del catálogo 01 (`01` factura, `03` boleta, `07` nota de crédito) y `tipo_doc_cliente` el del catálogo 06; las notas de crédito van en negativo con la serie-número del comprobante al que se refieren en `referencia`; los comprobantes en todos los estados aparecen con su estado, pero los dados de baja (`ANULADO`) y los rechazados van con importes en cero porque no tienen efecto tributario. Los comprobantes de prueba no se incluyen. Un periodo con otro formato responde 400 `VALIDACION` en `periodo`.

## Auditoría

Cada empresa tiene en su base la tabla `auditoria`, de solo lectura: la base rechaza modificar o borrar sus filas, salvo la depuración por retención. Se registra de dos formas:

- **Registro automático (`SOLICITUD`).** Toda escritura (`POST`, `PUT`, `PATCH`, `DELETE`) bajo `/api/v1/` que responde 2xx o 403 deja una fila con el usuario, la ruta, el método, el código HTTP, la IP, el id de solicitud, el módulo y el recurso. No se registran las lecturas, los errores de validación, las rutas públicas (`/api/v1/publico/`) ni los webhooks.
- **Acción detallada (`ACCION`).** Las acciones sensibles guardan además qué cambió (`cambios`: campo, antes y después) y un `detalle`. Reemplazan al registro automático de su solicitud y solo se guardan si la respuesta es 2xx; una lectura sensible (descargar una exportación o la propia auditoría) también queda.

También se registran el inicio de sesión en una empresa (`SESION.INICIADA`; la renovación del token no) y las acciones del sistema, como el precio programado que se aplica solo (actor `SISTEMA`). Lo hecho con un acceso de soporte `COMPLETO` queda con actor `SOPORTE`, el operador y el acceso. Si guardar la auditoría falla, la operación sigue: el fallo queda en el log y en la métrica `gestion_auditoria_fallos_total`.

Las credenciales, claves y tokens nunca se guardan: el cambio queda como `{"campo": …, "secreto": true}`. Vale para las credenciales de las pasarelas de pago, de los proveedores de facturación y de los canales de atención, el token de verificación del webhook y los parámetros cuyo código contiene `CLAVE`, `TOKEN`, `SECRET`, `PASSWORD`, `CONTRASENA` o `CREDENCIAL`. Tampoco van al detalle las máscaras de las credenciales ni los tokens de las direcciones de notificación.

### Códigos de acción

Formato `MODULO.VERBO_PARTICIPIO`. La columna `modulo` es el código del módulo (`CONFIGURACION`, `PRECIOS`, …).

| Área | Códigos | Sede |
|---|---|---|
| Inicio de un rol | `ROLES.INICIO_CAMBIADO` (inicio anterior y nuevo), `ROLES.INICIO_ORIGINAL` | — |
| Usuarios y roles | `USUARIOS.INVITACION_ENVIADA`, `USUARIOS.INVITACION_REENVIADA`, `USUARIOS.INVITACION_CANCELADA`, `USUARIOS.ROLES_CAMBIADOS` (nombres de los roles antes y después), `USUARIOS.USUARIO_ACTIVADO`, `USUARIOS.USUARIO_DESACTIVADO`, `USUARIOS.SEDES_ASIGNADAS`, `ROLES.ROL_CREADO`, `ROLES.ROL_EDITADO` | — |
| Parámetros y listas | `CONFIGURACION.PARAMETRO_CAMBIADO` (valor que regía, heredado o propio, y el nuevo; `nivel` EMPRESA o SEDE), `CONFIGURACION.PARAMETRO_CREADO`, `CONFIGURACION.LISTA_ELEMENTO_AGREGADO`, `…_EDITADO`, `…_ACTIVADO`, `…_DESACTIVADO`, `…_ELIMINADO` | la del parámetro por sede |
| Módulos | `CONFIGURACION.MODULO_ACTIVADO`, `CONFIGURACION.MODULO_DESACTIVADO` | — |
| Sedes | `SEDES.SEDE_CREADA`, `SEDES.SEDE_EDITADA`, `SEDES.SEDE_PRINCIPAL_CAMBIADA`, `SEDES.SEDE_DESACTIVADA`, `SEDES.SEDE_REACTIVADA` | la sede |
| Exportación de datos | `EXPORTACIONES.EXPORTACION_SOLICITADA`, `EXPORTACIONES.EXPORTACION_DESCARGADA` | — |
| Precios | `PRECIOS.PRECIO_CAMBIADO` (precio que regía y el nuevo; `origen` CAMBIO, PROGRAMADO o LOTE), `PRECIOS.PRECIO_PROGRAMADO`, `PRECIOS.PROGRAMADO_CANCELADO`, `PRECIOS.PRECIO_SEDE_QUITADO`, `PRECIOS.LOTE_APLICADO` (hasta 200 productos en el detalle; el resto, en el historial de precios) | la del precio por sede |
| Promociones | `PRECIOS.PROMOCION_CREADA`, `…_EDITADA`, `…_PAUSADA`, `…_REANUDADA`, `PRECIOS.CUPON_CREADO`, `…_EDITADO`, `…_DESACTIVADO`, `PRECIOS.CAMPANA_CREADA`, `…_EDITADA`, `…_CANCELADA` | la de una promoción de una sola sede |
| Caja | `CAJA.SESION_ABIERTA`, `CAJA.SESION_CERRADA` (esperado, contado, declarados por medio, diferencia, guardado, queda, observaciones), `CAJA.MOVIMIENTO_REGISTRADO`, `CAJA.MOVIMIENTO_REVERTIDO`, `CAJA.DINERO_SEPARADO`, `CAJA.FONDO_INGRESADO`, `CAJA.FONDO_RETIRADO`, `CAJA.FONDO_REVERTIDO` | la de la caja |
| Ventas | `VENTAS.VENTA_ANULADA` (estado antes y después, motivo, total, pagos), `VENTAS.VENTA_DEVUELTA` (número, total, líneas, motivo, reembolso a cuenta y en efectivo) | la de la venta |
| Inventario | `INVENTARIO.STOCK_AJUSTADO` (una por producto: cantidad del sistema y contada), `INVENTARIO.STOCK_TRANSFERIDO`, `INVENTARIO.TRASLADO_ENVIADO`, `…_RECIBIDO`, `…_ANULADO` | la del almacén, o la de origen o destino del traslado |
| Reportes | `REPORTES.REPORTE_EXPORTADO` (reporte, formato, filtros, filas) | — |
| Pagos en línea | `PAGOS.CUENTA_CONECTADA`, `PAGOS.CREDENCIALES_CAMBIADAS`, `PAGOS.CUENTA_ACTIVADA`, `PAGOS.CUENTA_DESACTIVADA`, `PAGOS.AMBIENTE_CAMBIADO`, `PAGOS.CUENTA_ELIMINADA` | — |
| Mesa de ayuda | `MESA_AYUDA.CANAL_CONECTADO`, `MESA_AYUDA.CREDENCIALES_CAMBIADAS`, `MESA_AYUDA.CANAL_ACTIVADO`, `MESA_AYUDA.CANAL_DESACTIVADO` | — |
| Facturación | `FACTURACION.CUENTA_CONECTADA`, `…_ACTIVADA`, `…_DESACTIVADA`, `…_ELIMINADA`, `FACTURACION.CREDENCIALES_REEMPLAZADAS`, `FACTURACION.SERIE_CREADA`, `…_EDITADA`, `…_ACTIVADA`, `…_DESACTIVADA`, `…_ELIMINADA`, `FACTURACION.ESTABLECIMIENTO_CAMBIADO`, `FACTURACION.COMPROBANTE_EMITIDO`, `…_REENVIADO`, `FACTURACION.BAJA_SOLICITADA` | la de la serie, el establecimiento o el comprobante |
| Auditoría | `AUDITORIA.DESCARGADA` (filtros y filas) | — |

Una operación que no cambia nada (un ajuste sin diferencia, activar algo ya activo, un precio igual) no deja acción: queda el registro automático. Los ingresos de caja por ventas y cobros, los márgenes de precios, el banner de campañas y las fechas especiales tienen solo el registro automático.

### Consulta

Con el módulo `CONFIGURACION` y el permiso `CONFIGURACION:AUDITORIA` (el rol Administrador lo recibe al sincronizar los módulos). No hay rutas para crear, editar ni borrar registros.

| Método | Ruta | Qué devuelve |
|---|---|---|
| `GET` | `/api/v1/registros-auditoria` | Registros del más reciente al más antiguo, paginados (`pagina` desde 0; `tamano` 50 por defecto, hasta 200), con el nombre del usuario o del operador |
| `GET` | `/api/v1/registros-auditoria/{registroId}` | Un registro completo: `cambios`, `detalle`, IP, id de solicitud y nombre de la sede |
| `GET` | `/api/v1/registros-auditoria/archivo` | CSV (UTF-8 con BOM) con los mismos filtros, hasta 50 000 filas; si pasan, 422 `AUDITORIA_DEMASIADAS_FILAS`. Las celdas que empiezan como fórmula llevan un apóstrofo delante |

Filtros: `desde` y `hasta` (días completos en hora de Lima, ambos incluidos; sin fechas, los últimos 7 días; el rango no pasa de 92 días, si no 400 `VALIDACION`), `usuarioId` (como usuario o como operador), `modulo`, `accion`, `recursoTipo`, `recursoId` y `sedeId`.

- **Por sede.** Un usuario con `CONFIGURACION:TODAS_LAS_SEDES` ve todo. Sin ese permiso ve solo los registros de sus sedes: los de toda la empresa (sin sede) no los ve, el filtro por una sede ajena devuelve una lista vacía y el detalle de un registro ajeno responde 404. La descarga sigue la misma regla.
- **Soporte.** Un operador ve la auditoría de una empresa solo con un acceso de soporte abierto sobre ella (`LECTURA` o `COMPLETO`), y cada consulta queda en el registro del acceso. El token de plataforma solo no basta.

### Retención

El parámetro global protegido `AUDITORIA_RETENCION_MESES` fija cuántos meses se guardan: 12 por defecto, de 3 a 60. Lo cambia un operador ADMIN con `PUT /api/v1/plataforma/parametros/AUDITORIA_RETENCION_MESES`; fuera de rango responde 400 `VALIDACION` y el valor no cambia. Los parámetros globales numéricos pueden tener un rango (`parametro_global.minimo` y `maximo`), extremos incluidos.

Cada día a las 03:30 (hora de Lima) se borran, en lotes de 5 000, los registros más antiguos que la retención en cada empresa que conserva su base, salvo las que tienen el esquema fallido o una restauración en curso. Si una empresa falla, queda en el log y se sigue con las demás. Se desactiva con `app.auditoria.programado=false`.

## Observabilidad

### Puerto de gestión

Las sondas y las métricas van en un puerto propio, distinto del de la API. El puerto de la API responde 404 a cualquier ruta `/actuator/...`.

| Variable | Por defecto | Uso |
|---|---|---|
| `PUERTO_GESTION` | `8081` | Puerto de gestión |
| `GESTION_DIRECCION` | `127.0.0.1` | Dirección en que escucha. Por defecto solo la máquina local; en una red privada de contenedores puede ser `0.0.0.0` |
| `LOG_FORMATO` | vacío | Vacío: logs en texto. `ecs`, `logstash` o `gelf`: una línea JSON por evento |

> **Advertencia:** no publique el puerto de gestión fuera de la red interna. No pide autenticación: lo protege que no sea alcanzable. No expone datos de empresas ni secretos, pero las métricas revelan los ids de las empresas y su actividad.

| Ruta | Uso |
|---|---|
| `GET /actuator/health/liveness` | Vida: 200 mientras el proceso funcione |
| `GET /actuator/health/readiness` | Disponibilidad: 200 si la base de control responde y terminó la migración inicial de las empresas; si no, 503. Una base de empresa caída no la afecta |
| `GET /actuator/health` | Salud general, sin detalles |
| `GET /actuator/prometheus` | Métricas en formato Prometheus |

Cualquier otra ruta de gestión (entorno, configuración, volcados, la página `/actuator`) responde 404.

### Métricas propias

| Métrica | Etiquetas | Significado |
|---|---|---|
| `gestion_empresa_solicitudes_total` | `empresa` (id), `resultado` (`ok`, `cliente`, `servidor`) | Solicitudes de cada empresa según su resultado (2xx/3xx, 4xx, 5xx), lecturas y tienda web incluidas |
| `gestion_empresa_latencia_seconds` | `empresa` | Latencia de las solicitudes de cada empresa |
| `hikaricp_connections*` | `pool` (`control` o `empresa-<id>`) | Conexiones del pool de control y de cada empresa; la serie de una empresa se retira al cerrarse su pool |
| `gestion_aprovisionamiento_pendientes` | | Trabajos pendientes de aprovisionamiento (se consulta a lo más una vez por minuto) |
| `gestion_respaldos_fallidos_total` | | Respaldos fallidos desde el arranque |
| `gestion_auditoria_fallos_total` | | Fallos al guardar la auditoría |

Las empresas se identifican solo por su id. Las métricas `gestion_empresa_*` aceptan como máximo `app.observabilidad.max-empresas` empresas distintas (500 por defecto); pasado el tope, las nuevas no agregan series.

### Id de solicitud y logs

- Cada respuesta lleva la cabecera `X-Id-Solicitud`, y los errores el campo `idSolicitud` con el mismo valor: es el dato que el usuario pasa a soporte. Un `X-Request-Id` entrante se conserva solo si viene de `PROXIES_CONFIABLES` y tiene de 8 a 64 letras, números o guiones; si no, se genera uno.
- Cada línea del log lleva `[id de solicitud] emp=<empresa> usr=<usuario> acc=<acceso de soporte>`; en JSON, los campos `solicitud`, `empresa`, `usuario` y `acceso`. Los logs no escriben tokens, contraseñas ni la cabecera `Authorization`.
- Un error inesperado se registra con su id de solicitud y responde 500 `ERROR_INTERNO` sin detalles internos.

### Estado técnico de una empresa

`GET /api/v1/plataforma/empresas/{empresaId}/estado-tecnico` (operadores ADMIN y SOPORTE) devuelve el estado de la empresa, si su base responde y la versión de su esquema, su pool, sus solicitudes (`ok`, `cliente`, `servidor`) desde el arranque, el último error 5xx con su ruta e id de solicitud, y el último respaldo. El pool, las solicitudes y el último error llevan `"alcance": "INSTANCIA"`: con varias instancias, cada una cuenta lo suyo. Si la base de la empresa no responde, el resto se devuelve igual con `base.disponible: false`.

## Respaldos, restauración, exportación y baja

**Respaldos.** La plataforma respalda la base y los archivos de cada empresa `ACTIVA`, `VENCIDA` o `SUSPENDIDA`. El respaldo se toma dentro de la aplicación, con `COPY` en una sola foto (`REPEATABLE READ`), así que una venta a medio registrar no queda a medias en él. Es un ZIP con `manifiesto.json` (versión de migraciones, tablas con sus columnas en orden de carga y secuencias), un CSV por tabla, los archivos y `conteos.json` (filas por tabla y archivos con su tamaño). Se cifra por segmentos con AES-256-GCM, se guarda con su huella SHA-256 y se relee completo al terminar: si no se descifra o la huella no coincide, queda `FALLIDO`. La base de control (empresas, cuentas, suscripciones) no entra en estos respaldos: se respalda con las herramientas del servidor de PostgreSQL.

La clave `RESPALDOS_CLAVE_CIFRADO` no se guarda junto a los respaldos: custódiela en el gestor de secretos del despliegue, porque sin ella ningún respaldo se puede leer. Para rotarla, ponga la nueva en `RESPALDOS_CLAVE_CIFRADO` y la anterior en `RESPALDOS_CLAVES_ANTERIORES`. Los respaldos nuevos usan la nueva y los anteriores se siguen restaurando hasta que venzan. `RESPALDOS_DIRECTORIO` debe estar en otro volumen que las bases, para que un disco dañado no se lleve los dos.

**Carpetas privadas.** Al arrancar, la carpeta de respaldos (`app.respaldos.directorio`) y la de archivos de las empresas (`app.archivos.dir`) se crean solo para el usuario del servicio (0700), con archivos 0600. Si una ya existe con permisos para el grupo u otros, se cierra a 0700 y queda un aviso en el registro. Si es un enlace simbólico o pertenece a otro usuario, la aplicación no arranca. En un sistema de archivos sin permisos POSIX (Windows) arranca con un aviso.

La cola de respaldos, restauraciones y exportaciones corre en hilos propios (`app.respaldos.hilos`, 1 por defecto, hasta 8), así que un respaldo largo no detiene las demás tareas programadas. Entre un respaldo y otro se atienden primero las restauraciones pendientes. Un respaldo solo queda `INVALIDO` si el archivo está alterado, truncado o su huella no coincide. Si falta la clave con que se cifró o falla la lectura del disco, solo falla la restauración: al agregar la clave en `RESPALDOS_CLAVES_ANTERIORES` puede volver a intentarse.

- Automático: a las 02:00 se encola uno por empresa y día (`AUTOMATICO`). Un ejecutor los procesa cada 30 segundos, de a uno; el fallo de una empresa no detiene a las demás.
- Manual: `POST /api/v1/plataforma/empresas/{empresaId}/respaldos {motivo}` (ADMIN o SOPORTE) responde 202 con el respaldo `EN_CURSO`; si ya hay uno en curso, 409 `RESPALDO_EN_CURSO`.
- `GET /api/v1/plataforma/empresas/{empresaId}/respaldos` (ADMIN o SOPORTE): tipo (`AUTOMATICO`, `MANUAL`, `PREVIO_RESTAURACION`), estado (`EN_CURSO`, `COMPLETADO`, `FALLIDO`, `INVALIDO`), fechas, versión, tamaño, filas por tabla, archivos, motivo, operador y error. La ficha de la empresa muestra `ultimoRespaldo` y `baja`.
- `DELETE /api/v1/plataforma/empresas/{empresaId}/respaldos/{respaldoId}` (ADMIN). El último completado, uno en curso o uno usado por una restauración responden 409 `RESPALDO_EN_USO`. Queda en el historial (`RESPALDO`).
- `GET /api/v1/plataforma/respaldos-fallidos` (ADMIN o SOPORTE): empresas cuyo último intento falló o que llevan más de 48 horas sin un respaldo completado, con la causa y la fecha del último correcto.
- Retención, a las 04:00: los automáticos completados duran `RESPALDOS_RETENCION_DIAS` días (parámetro global, 14 por defecto, de 3 a 365). Los manuales y los previos a una restauración no vencen. Los fallidos se borran a los 7 días. El último completado de cada empresa nunca se borra.
- Al arrancar, un respaldo que quedó a medias vuelve a la cola; tras 3 intentos queda `FALLIDO`.

**Restauración.** `POST /api/v1/plataforma/empresas/{empresaId}/respaldos/{respaldoId}/restauracion {motivo, ruc}` (solo ADMIN) responde 202. El RUC debe coincidir (400 `CONFIRMACION_INVALIDA`). Solo se restaura un respaldo `COMPLETADO` (409 `RESPALDO_NO_RESTAURABLE`), y hay una restauración a la vez por empresa (409 `RESTAURACION_EN_CURSO`).

1. La empresa entra en mantenimiento: su API, su tienda web, sus webhooks y sus procesos programados responden 503 `EMPRESA_EN_MANTENIMIENTO` o la saltan. Las demás empresas siguen igual.
2. Se verifica la huella del respaldo; si no coincide, queda `INVALIDO` y no se toca nada.
3. Se toma un respaldo `PREVIO_RESTAURACION` del estado actual, para poder deshacer.
4. Se crea una base nueva (`<base>_r<fecha>`), se migra a la versión del respaldo, se cargan las tablas, los archivos y las secuencias, se comprueban los conteos y se migra a la versión actual.
5. Se cambian la base y los archivos de la empresa, y el historial registra la restauración (`RESTAURACION`).

Si algo falla, la restauración queda `FALLIDA`, la base nueva se elimina y la empresa sigue en su base y sus archivos de siempre. Si la aplicación se reinicia en medio, la restauración queda `FALLIDA` con "Interrumpida por reinicio" y la empresa sale de mantenimiento. La base y los archivos anteriores se conservan `RESTAURACION_RETENCION_DIAS` días (7 por defecto, de 1 a 30) y se eliminan a las 04:00. `GET /api/v1/plataforma/empresas/{empresaId}/restauraciones` lista las restauraciones con su respaldo, el respaldo previo, la base anterior y cuándo se eliminó.

**Exportación de datos.** Con el permiso `CONFIGURACION:EXPORTAR_DATOS` (incluido en el rol Administrador):

- `POST /api/v1/exportaciones-datos` responde 202 con la exportación `PENDIENTE`. Si ya hay una pendiente o en curso, responde 409 `EXPORTACION_EN_CURSO`.
- `GET /api/v1/exportaciones-datos` lista las exportaciones: `PENDIENTE`, `EN_CURSO`, `LISTA`, `FALLIDA` o `VENCIDA`.
- `GET /api/v1/exportaciones-datos/{exportacionId}/archivo` descarga `exportacion-<ruc>-<fecha>.zip` y registra la descarga. Está disponible 7 días; después responde 410 `EXPORTACION_VENCIDA`.

El ZIP trae un CSV por tabla (UTF-8 con BOM, coma como separador, fechas ISO en hora de Lima, decimales con punto) y `usuarios.csv` (nombre, correo, estado y roles). También trae `archivos/`, `diccionario.csv` (archivo, tabla, filas y columnas omitidas) y `LEEME.txt`. Nunca incluye claves, tokens, hashes, credenciales ni valores cifrados: esas columnas se omiten y el diccionario las nombra. La excepción es el hash SUNAT de los comprobantes (`comprobante.hash`), que es público porque va impreso en cada comprobante y en su QR. Un texto que empieza con `=`, `+`, `-`, `@`, tabulación o retorno de carro sale con un apóstrofo delante, para que Excel no lo ejecute como fórmula; los números no cambian, y los respaldos guardan siempre el valor exacto. Los CSV de reportes y simuladores aplican la misma regla. Una empresa `VENCIDA`, `SUSPENDIDA` o `DADA_DE_BAJA` dentro de su plazo puede exportar. Una exportación que estaba en curso al reiniciar vuelve a la cola.

**Baja de una empresa.**

- La empresa: `POST /api/v1/baja {motivo, ruc}`, con el permiso `CONFIGURACION:USUARIOS` y la sesión de un usuario propio. Un acceso de soporte no puede.
- Un operador ADMIN: `POST /api/v1/plataforma/empresas/{empresaId}/baja {motivo}`.
- Automática: a las 00:20, la empresa que lleva `VENCIDA` más de `DIAS_VENCIDA_PARA_BAJA` días (180 por defecto, de 0 a 730; 0 la desactiva) se da de baja. Desde 30 días antes ve el aviso `BAJA_EMPRESA` en su bandeja (permiso `CONFIGURACION:MODULOS`). Una empresa `SUSPENDIDA` nunca se da de baja sola.

La empresa queda `DADA_DE_BAJA` durante `DIAS_RETIRO_DATOS` días (30 por defecto, de 7 a 90). En ese plazo sus usuarios inician sesión, consultan y exportan. Cualquier otra escritura responde 403 `EMPRESA_DADA_DE_BAJA`, los pagos y el cambio de plan responden 409 `EMPRESA_DADA_DE_BAJA`, y su tienda web responde 404. Dentro del plazo, `POST /api/v1/plataforma/empresas/{empresaId}/baja/reversion {motivo}` (ADMIN) la devuelve a `ACTIVA` o `VENCIDA` según su suscripción; después responde 409 `BAJA_NO_REVERSIBLE`.

Al terminar el plazo, el proceso de las 00:20 elimina la base, los archivos, los respaldos, las exportaciones y las bases anteriores de restauraciones. También quita el acceso de sus usuarios (las cuentas y sus otras empresas se conservan), sus direcciones de tienda, pasarela y canales, sus datos de contacto y sus notas internas. La empresa queda `ELIMINADA` con su RUC, razón social, plan, fechas, motivo de la baja, historial y pagos. Cada paso se registra; si uno falla, la empresa sigue `DADA_DE_BAJA` con el error y la noche siguiente se completa lo que faltó. El RUC de una empresa `ELIMINADA` puede registrarse de nuevo como empresa nueva; el de una `DADA_DE_BAJA` no. Los datos personales se eliminan conforme a la Ley 29733 (protección de datos personales). Los pagos de suscripción se conservan porque son registros contables de la plataforma.

| Variable | Uso |
|---|---|
| `RESPALDOS_CLAVE_CIFRADO` | Clave AES-256 en Base64 (32 bytes) para cifrar los respaldos. Sin ella no se toman respaldos y todas las empresas aparecen en `respaldos-fallidos` |
| `RESPALDOS_CLAVES_ANTERIORES` | Claves anteriores separadas por comas, para restaurar respaldos tomados antes de rotar la clave |
| `RESPALDOS_DIRECTORIO` | Carpeta de los respaldos y exportaciones (por defecto `<tmp>/gestion-respaldos`). Debe estar fuera de la carpeta de archivos de las empresas |

## Topes de rangos, tamaños y ejecuciones

Cambio `limitar-rangos-y-ejecuciones` (#18). Todavía no hay un límite de solicitudes delante de la API, así que cada operación que trabaja por día, por línea o por archivo cuenta antes de empezar:

| Operación | Tope | Más que el tope |
|---|---|---|
| Simular una promoción o una campaña | 366 días | 400 en `promocion.hasta` o `campanaId` |
| Crear o editar una campaña | 366 días | 400 en `hasta` |
| Buscar sesiones de caja (`GET /cajas/sesiones`) | 92 días | 400 en `hasta` |
| Listar reportes diarios (`GET /ventas/reportes-diarios`) | 92 días; el fin no puede ser anterior al inicio | 400 en `hasta` |
| Ingreso masivo y ajuste de inventario | 10 000 líneas, contadas antes de buscar códigos | 400 en `lineas` o `conteos` |
| Mes de inicio de un régimen tributario | de 2000-01 a 12 meses después del mes actual | 400 en `desde` |
| Descarga de un adjunto de WhatsApp | 16 MB; 10 s para conectar y 30 s sin recibir datos | se corta y el mensaje queda con el error del adjunto |
| Reportes corriendo a la vez (ejecución, vista previa o exportación) | 2 por usuario y 4 por empresa | 429 `DEMASIADAS_SOLICITUDES` con `Retry-After: 5` |
| Tickets del proveedor simulado de facturación | 10 000 | se descartan los más antiguos |
| Promociones pasadas de las que aprende el simulador (estimación por historial) | las que empezaron en los últimos 366 días | las más antiguas no se usan para aprender |

- Las promociones pueden durar más de 366 días; solo su simulación tiene el tope.
- Un régimen guardado antes del cambio con un inicio anterior a 2000-01 se calcula desde 2000-01.
- La exportación ocupa su lugar hasta terminar de generar el Excel, CSV o PDF, no solo durante la consulta.
- Los topes de reportes se configuran con `reportes.max-ejecuciones-usuario` y `reportes.max-ejecuciones-empresa`. Cuentan por instancia de la aplicación: con varias instancias, el tope real se multiplica.
- **Cambio incompatible:** un cliente de la API que pedía rangos más largos de sesiones o de reportes diarios recibe 400 y debe pedir por trimestres; uno que corre muchos reportes a la vez recibe 429 y reintenta.

## Reversiones, contactos del chat, avisos y fotos

Cambio `proteger-reversion-chat-y-avisos` (#19):

- **Reversión a mano.** `POST /inventario/movimientos/{id}/reversion` responde 422 `MOVIMIENTO_DE_DOCUMENTO` si el movimiento es de una venta (`VENTA`), una devolución de venta (`DEVOLUCION_VENTA`), un traslado (`TRASLADO_ENVIO`, `TRASLADO_RECEPCION`, `TRASLADO_ANULACION`) o una recepción de compra (clave `recepcion:<id>`). El mensaje dice cómo corregir cada caso: anular la venta o registrar una devolución; un ajuste de inventario para una devolución de venta o una recepción aprobada, que no se anula; anular el traslado si sigue en camino, o registrar otro traslado o un ajuste. Anular el documento revierte su movimiento como antes. También cubre el issue #38. Los ingresos, salidas, transferencias y ajustes registrados a mano se revierten igual que siempre.
- **Teléfono del chat web sin verificar.** Cada chat crea su propio contacto. El teléfono que escribe el visitante queda en `telefonoSinVerificar` (en la ficha y en `contacto` del resumen de la conversación) y no en `telefono`. No liga el chat a otro contacto ni a un cliente, ni cierra la conversación de otro. La ficha sugiere el contacto con ese teléfono verificado (`mismoTelefono`) y los clientes con ese teléfono; los pedidos web salen solo del teléfono verificado. Un WhatsApp de ese número crea o usa su propio contacto.
- **Migración `V1_66`.** Los contactos que solo tenían chats web pasan su teléfono a sin verificar. Su vínculo con un cliente, si lo tenían, queda como estaba: revíselo y desvincúlelo a mano si no corresponde.
- **Pedido web en una línea.** El nombre, la dirección y la referencia con saltos de línea, tabulaciones u otros caracteres de control responden 400 en su campo. La nota puede tener varias líneas.
- **Plantillas de WhatsApp.** Antes de enviar, cada parámetro pasa sus saltos de línea, tabulaciones y espacios seguidos a un solo espacio, porque WhatsApp rechaza esos parámetros. Vale para los avisos de pedidos y tributos y para las plantillas de la mesa de ayuda.
- **Fotos.** Dos subidas a la vez al mismo producto se esperan antes de contar: el tope de 5 fotos se cumple.

## Stock al revertir y mudar almacenes

Cambio `cuadrar-stock-al-revertir-y-mudar` (#39, #40 y #41):

- **Una sola reversión por movimiento.** La reversión bloquea el movimiento antes de mirar su estado: si llegan dos a la vez, la segunda espera y responde 409. La migración `V1_67` agrega un índice único sobre `movimiento.revierte_a` como respaldo; fallaría si una base ya tuviera dos reversiones del mismo movimiento.
- **Almacén que cambia durante un movimiento.** Ingresos, salidas, transferencias, ajustes, reversiones, traslados, ventas y devoluciones fijan sus almacenes después de bloquear los productos. Si la sede o el estado de un almacén cambiaron desde que se leyeron, responden 409 `ALMACEN_CAMBIO` ("El almacén cambió mientras se registraba la operación; vuelva a intentarlo") sin mover stock. Varios movimientos comparten ese bloqueo; una mudanza o un cierre los esperan.
- **Mudanza con traslados en camino.** Ver la administración de sedes: 409 hasta que se reciba o se anule el traslado.
- **Cierre de una sede.** Se bloquea primero la sede y luego sus almacenes. Una mudanza que sale de la sede termina antes y no se deshace; una que entra a la sede que se cierra responde 409 `SEDE_INACTIVA`. Crear, mudar o reactivar un almacén fija antes la sede de destino; si al reactivar el almacén cambió de sede entre medio, responde 409 `ALMACEN_CAMBIO`.
- **Detalle de un traslado ajeno.** 404, no 403 (ver traslados).

## Cantidades y costos sin redondear

Cambio `no-redondear-cantidades-del-inventario` (#34). **Cambio incompatible:** las cantidades se guardan con 3 decimales y los costos con 4; lo que no cabe da error en su línea en vez de guardarse redondeado. Los ceros finales no cuentan (`1.5000` vale).

- **Movimientos** (ingresos, ingreso masivo, salidas, transferencias y ajustes por conteo) y **ventas**: 422 `LINEAS_INVALIDAS` con la línea y el campo (`cantidad`, `costoUnitario` o `cantidadContada`), sin mover el stock ni dejar la venta o su pago. Una cantidad como `0.0004`, que quedaría en cero, también.
- **Presentaciones:** se revisa la cantidad convertida a unidades del producto, que es la que se guarda. 0.5 cajas de 12 son 6 y entran; 0.5 de una presentación de 0.333 son 0.1665 y dan error, con el mensaje "Son 0.1665 unidades del producto: máximo 3 decimales".
- **Costos:** el costo escrito admite 4 decimales. Con presentación se divide entre el factor y se redondea a 4: una caja de 12 a 10.00 da 0.8333 por unidad. El costo que calcula el sistema al devolver o anular una venta no se rechaza.
- **Devoluciones de venta:** 400 en `lineas`.
- **Traslados** (despacho, solicitud y recepción): 400 `VALIDACION` con la línea en `cantidad` o `cantidadRecibida`.
- Los movimientos ya registrados no cambian, y las líneas de compras, de pedidos de compra y el factor de una presentación siguen fuera de esta regla.

## Pruebas

```powershell
mvn -pl app test
```

Las pruebas levantan un PostgreSQL embebido (zonky), así que no necesitan Docker ni una base externa. Cubren los escenarios de los specs de los cambios OpenSpec `fundacion-saas-nucleo-tienda`, `caja-y-guardado`, `cuentas-por-cobrar`, `planilla`, `compras`, `cuentas-y-prestamos`, `gastos-fijos-y-alquileres`, `notificaciones-y-tributos`, `precios-y-promociones`, `simuladores`, `reportes-personalizados`, `backoffice-plataforma`, `variantes-de-producto`, `convencion-de-rutas`, `tienda-web`, `promociones-por-canal`, `pagos-en-linea`, `crm-mesa-de-ayuda`, `respaldo-y-exportacion-datos`, `auditoria-y-observabilidad`, `completar-filtros-por-sede`, `marca-de-empresa`, `limitar-combinaciones-variantes`, `atar-chat-web-al-visitante`, `limitar-rangos-y-ejecuciones`, `proteger-reversion-chat-y-avisos`, `exigir-finanzas-al-pagar-desde-cuenta`, `ocultar-deuda-de-proveedores`, `cuadrar-stock-al-revertir-y-mudar`, `no-redondear-cantidades-del-inventario`, `separar-cese-y-acceso`, `limitar-casos-por-responsable`, `cobrar-ultimo-mes-alquiler`, `inicio-por-rol-y-persona` y `tareas-y-agenda-del-inicio`. También incluyen pruebas de extremo a extremo con dos empresas, con las hojas del cuaderno de caja, con la libreta de asistencia y pagos del personal, con el cuaderno de ingresos de mercadería, con un mes de cuentas y préstamos de la tienda, con un trimestre del local alquilado, un stand subarrendado y sus gastos fijos, con una tienda en el RMT que recibe su resumen de avisos por correo y WhatsApp, y con una tienda de ropa que ajusta sus precios tras una compra y vende con promociones, descuento de personal y cupón, y con una tienda que revisa su rentabilidad, simula promociones y una subida de precio, lanza la mejor promoción desde su escenario y la compara con lo vendido, y con una tienda que arma sus reportes de ventas por categoría, stock valorizado y deudas vencidas, los ejecuta con otro rango de fechas, los duplica para una sede y los descarga en Excel, CSV y PDF, y con una tienda de ropa que crea su modelo de polo, genera tallas y colores, vende una variante, consulta la matriz de stock y aplica una promoción a todo el modelo, y con una tienda que publica su tienda web, recibe pedidos por WhatsApp y por la web, los ajusta, confirma, entrega y deja vencer, y rechaza un teléfono bloqueado y un captcha inválido, y con una campaña del Día de la Madre que vende una oferta relámpago solo por WhatsApp con cupo, la simula, la compara con lo vendido por canal y avisa de una fecha especial sin campaña, y con una tienda que cobra en línea con la pasarela simulada: pedido pagado por notificación y entregado, pedido expirado, pago tardío sin stock cancelado con reembolso, reembolso parcial, notificación falsificada y conciliación del día, y con un día de atención por WhatsApp y por el chat web: mensaje fuera de horario, pedido y foto de una clienta, respuesta rápida leída, ticket de reclamo resuelto en plazo, métricas del día y anonimización de un contacto. Los canales de correo y WhatsApp, la Graph API de Meta y el captcha se reemplazan por dobles (`CanalesDePrueba`).

Para correr la suite completa de todos los módulos, ejecute desde `backend`:

```powershell
mvn test
```

## Decisiones

El diseño completo (multi-tenancy por base, módulos híbridos control/empresa, parámetros con herencia, hoja de ruta) está en `../openspec/changes/fundacion-saas-nucleo-tienda/design.md`.
