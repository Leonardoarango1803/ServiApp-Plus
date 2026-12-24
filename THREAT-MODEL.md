# Threat model: Plataforma de gestión ERP + CRM para tiendas
<!-- threat-model-format: 1 -->

> BORRADOR escrito por un agente a partir del código. Las afirmaciones marcadas "(assumed)" no están en el
> repositorio: el dueño debe confirmarlas o corregirlas. No es la palabra de los dueños hasta que uno lo lea.

## System
SaaS multiempresa para pequeñas tiendas peruanas: un solo backend Spring Boot (monolito modular, `backend/`) con una
base de datos de control (cuentas, empresas, planes, operadores) y una base PostgreSQL propia por empresa. Expone una
API REST con JWT a los usuarios de cada empresa, una API de plataforma a los operadores, y rutas públicas para la tienda
web, las notificaciones de pasarelas de pago y los webhooks de WhatsApp. Expuesto a internet (assumed), detrás de un
proxy con TLS (assumed). No se despliegan: `backend/app/src/test/**`, `openspec/**`, `PROTOTYPE/**`, `.claude/**`.

## Principals
- P1 Visitante anónimo de internet: cliente de una tienda web, quien se registra o intenta iniciar sesión. Controls:
  cuerpo, ruta (slug de tienda, códigos de seguimiento) y cabeceras de `/api/v1/publico/**`, `/api/v1/registro/**` y
  `/api/v1/auth/sesiones*`. Trusted for: nothing.
- P2 Servicio externo que llama un webhook: pasarela de pago o WhatsApp Cloud. Controls: el token de la URL y el
  cuerpo de `/api/v1/publico/pagos/notificaciones/{token}` y `/api/v1/publico/mesa-ayuda/whatsapp/{token}`. Trusted
  for: informar eventos de su cuenta, solo si la firma o el token coinciden.
- P3 Usuario de una empresa con un rol limitado (cajero, encargado, supervisor), asignado a una o varias sedes.
  Controls: todo el cuerpo y la ruta de la API autenticada. Trusted for: lo que dan sus permisos (`MODULO:ACCION`) y
  solo en sus sedes, salvo `CONFIGURACION:TODAS_LAS_SEDES`.
- P4 Usuario de otra empresa (otro inquilino) de la misma plataforma. Controls: igual que P3 en su empresa. Trusted
  for: nothing en la empresa ajena.
- P5 Administrador de la empresa (dueño). Controls: roles, usuarios, configuración, módulos contratados activos.
  Trusted for: todo dentro de su empresa; nada en otra empresa ni en la plataforma.
- P6 Operador de plataforma SOPORTE: entra a una empresa solo con un acceso de soporte abierto, con plazo y modo
  (lectura o escritura). Trusted for: lo que diga ese acceso, registrado en bitácora.
- P7 Operador de plataforma ADMIN y quien despliega (variables de entorno, claves). Trusted for: todo (assumed).

## Assets
- A1 Aislamiento entre empresas: datos comerciales, clientes (DNI, teléfonos, direcciones), empleados y planilla.
- A2 Dinero: cobros en línea, caja, cuentas por cobrar y pagar, precios.
- A3 Credenciales y sesiones: claves de usuarios, tokens de acceso y renovación, clave privada JWT, claves de
  pasarelas y de WhatsApp guardadas por empresa.
- A4 Respaldos y exportaciones de cada empresa (contienen toda su base).
- A5 Disponibilidad de la plataforma compartida para todas las empresas.

## Wanted
- W1 Un usuario de una empresa lee o modifica datos de otra empresa (token, contexto, conexión de base, respaldo o
  exportación cruzados). Where: S1, S2, S6. Why: es la promesa central del SaaS. (assumed)
- W2 Saltar autenticación o mantener una sesión que debería haber terminado: token de renovación reutilizado,
  membresía desactivada, acceso de soporte vencido, usuario bloqueado. Where: S1, S2, S3. (assumed)
- W3 Un usuario con rol limitado ejecuta una acción sin su permiso, o en una sede que no tiene asignada. Where: S2,
  S7. (assumed)
- W4 Un visitante anónimo de la tienda web obtiene datos de otra empresa o de otros clientes, fija precios o totales,
  o marca un pedido como pagado sin pagar. Where: S4, S5. (assumed)
- W5 Un webhook falsificado cambia el estado de un cobro o inyecta mensajes en la empresa equivocada. Where: S5, S8.
  (assumed)
- W6 Un operador SOPORTE actúa fuera del alcance, el plazo o el modo de su acceso, o sin dejar bitácora. Where: S3.
  (assumed)
- W7 Una petición anónima agota recursos compartidos (pools de conexiones por empresa, colas, almacenamiento).
  Where: S1, S4. (assumed)

## Not wanted
(Sin entradas: los dueños aún no han indicado reportes que no atienden.)

## Validation
- V1 Un hallazgo nombra la petición HTTP (método y ruta), el principal que la envía, y el camino del controlador a la
  operación, con archivo y símbolo en cada paso.
- V2 Un hallazgo de aislamiento muestra de dónde sale el `empresaId` usado para elegir la base y por qué no es el del
  token o el del slug validado.
- V3 Las pruebas de integración usan PostgreSQL embebido: `mvn -o test -pl app -am -Dtest=<Clase>` desde `backend/`.
  Las pruebas de referencia de aislamiento son `AislamientoEmpresasTest` y `AccesoSedesTest`. Ningún paso de una
  auditoría de solo lectura las ejecuta.

## Surfaces
### S1 Autenticación, sesiones, usuarios y roles
- paths: `backend/auth/**`
- reached by: P1, P3, P4, P5
- input: correo y clave, token de renovación, empresa elegida, usuarios y roles a crear
- invariants:
  - I1 Tras varios intentos fallidos el usuario queda bloqueado un tiempo. Enforced: `backend/auth/src/main/java/pe/gestion/auth/control/Usuario.java` `bloqueado`.
  - I2 Solo se emite un token de acceso para una empresa si la membresía del usuario está activa. Enforced: `backend/auth/src/main/java/pe/gestion/auth/servicio/AutenticacionServicio.java` `seleccionarEmpresa`.
  - I3 Un token de renovación reutilizado revoca toda su familia; al renovar se vuelve a exigir membresía activa. Enforced: `AutenticacionServicio.java` `renovar`.
  - I4 Los tokens se firman con RSA y se verifican con la clave pública. Enforced: `backend/auth/src/main/java/pe/gestion/auth/seguridad/ConfiguracionSeguridad.java` `jwtDecoder`, `EmisorTokens`.
  - I5 Las rutas de inicio de sesión y registro tienen límite de peticiones por IP. Enforced: `backend/auth/src/main/java/pe/gestion/auth/seguridad/LimitadorSolicitudesIp.java`.
- sinks: emisión de tokens, cambio de claves, asignación de roles y permisos

### S2 Contexto de empresa, módulos y permisos (API autenticada)
- paths: `backend/plataforma/src/main/java/pe/gestion/plataforma/empresas/**`, `backend/plataforma/src/main/java/pe/gestion/plataforma/modulos/**`, `backend/compartido/src/main/java/pe/gestion/compartido/persistencia/**`, `backend/compartido/src/main/java/pe/gestion/compartido/seguridad/**`
- reached by: P3, P4, P5, P6
- input: el JWT (claims `emp`, `permisos`, `soporte`), la ruta y el método
- invariants:
  - I6 La empresa de una petición autenticada sale solo del claim `emp` del token, se valida su estado y se fija en `ContextoEmpresa`, que elige la base. Enforced: `FiltroContextoEmpresa` `doFilterInternal`; `ResolutorEmpresaActual`; `ProveedorConexionesEmpresa`.
  - I7 Una empresa VENCIDA, SUSPENDIDA o DADA_DE_BAJA solo puede leer y exportar. Enforced: `FiltroContextoEmpresa` `escrituraPermitida`.
  - I8 Un módulo no contratado o inactivo responde 403. Enforced: `backend/plataforma/src/main/java/pe/gestion/plataforma/modulos/InterceptorModulos.java`.
  - I9 Cada operación de negocio exige su permiso con `@PreAuthorize("hasAuthority('MODULO:ACCION')")` en el controlador.
- sinks: selección de la base de datos de la empresa; todas las escrituras de negocio

### S3 API de plataforma y acceso de soporte
- paths: `backend/plataforma/**`
- reached by: P6, P7
- input: rutas `/api/v1/plataforma/**`, empresa destino, planes, módulos, accesos de soporte
- invariants:
  - I10 `/api/v1/plataforma/**` exige la autoridad `PLATAFORMA`. Enforced: `ConfiguracionSeguridad` `cadenaSeguridad`.
  - I11 Un token de soporte solo vale con su acceso abierto, para su empresa y, en modo lectura, solo para métodos de lectura; cada petición queda registrada. Enforced: `FiltroContextoEmpresa` `doFilterInternal`, `AccesosSoporte`.
- sinks: alta, suspensión y baja de empresas; restauración de respaldos; planes y módulos

### S4 Tienda web pública
- paths: `backend/tienda/tiendaweb/**`
- reached by: P1
- input: slug de la tienda, carrito, datos del cliente, forma de entrega, cupón, código de seguimiento, chat
- invariants:
  - I12 En `/api/v1/publico/**` se ignora todo token; la empresa sale del slug y exige empresa activa, tienda publicada y módulo TIENDA_WEB. Enforced: `ConfiguracionSeguridad` `resolutorToken`; `FiltroContextoEmpresa` `publica`.
  - I13 Los precios y totales del pedido se calculan en el servidor, nunca se toman del cliente. Enforced: `backend/tienda/tiendaweb/src/main/java/pe/gestion/tiendaweb/servicio/CalculoServicio.java`.
- sinks: creación de pedidos, reserva de stock, datos personales de clientes

### S5 Cobros en línea y notificaciones de pasarelas
- paths: `backend/tienda/pagos/**`
- reached by: P1, P2, P5
- input: token de la URL de notificación, cuerpo y firma de la pasarela, claves de la pasarela configuradas por P5
- invariants:
  - I14 La empresa de una notificación sale del token de la cuenta de pasarela en la URL. Enforced: `FiltroContextoEmpresa` `notificacion`.
  - I15 Una notificación solo cambia un cobro si su firma es válida para la cuenta de esa empresa. Enforced: `backend/tienda/pagos/src/main/java/pe/gestion/pagos/servicio/NotificacionesServicio.java`, `pasarelas/PasarelaPago.java`.
  - I16 Las claves de pasarela se guardan cifradas. Enforced: `backend/compartido/src/main/java/pe/gestion/compartido/seguridad/CifradorAesGcm.java`.
- sinks: estado de cobros y pedidos, confirmación de ventas

### S6 Respaldos, restauración, exportación y baja
- paths: `backend/plataforma/src/main/java/pe/gestion/plataforma/respaldos/**`, `backend/compartido/src/main/java/pe/gestion/compartido/respaldo/**`
- reached by: P5 (exportar, darse de baja), P6, P7
- input: empresa destino, respaldo elegido, tablas exportadas
- invariants:
  - I17 Los respaldos se cifran y se verifican antes de restaurar. Enforced: `backend/compartido/src/main/java/pe/gestion/compartido/respaldo/CifradoFlujo.java`.
- sinks: lectura y escritura de bases completas, archivos de la empresa, eliminación definitiva

### S7 Acceso por sede
- paths: `backend/plataforma/src/main/java/pe/gestion/plataforma/sedes/**`, `backend/tienda/**/servicio/**`
- reached by: P3
- input: `sedeId` en cuerpo o parámetros
- invariants:
  - I18 Una operación con `sedeId` ajena responde 403 `SEDE_NO_PERMITIDA`; sin `sedeId`, las consultas se limitan a las sedes del usuario. Enforced: `SedesServicio` `resolver`, `resolverParaEscribir`, `paraConsulta`.
- sinks: ventas, caja, traslados, precios y avisos por sede

### S8 Webhook de WhatsApp de la mesa de ayuda
- paths: `backend/tienda/mesaayuda/**`
- reached by: P2
- input: token de la URL, cuerpo y firma del mensaje, adjuntos
- invariants:
  - I19 La empresa sale del token del canal y el cuerpo se verifica con la firma del canal. Enforced: `FiltroContextoEmpresa` `webhookCanal`; `backend/tienda/mesaayuda/src/main/java/pe/gestion/mesaayuda/canales/WhatsAppCloud.java`.
- sinks: tickets, mensajes y adjuntos de clientes

## Global invariants
- G1 Ningún dato de una empresa se lee o escribe fuera de la base elegida por `ContextoEmpresa` para esa petición o tarea. Enforced: `ProveedorConexionesEmpresa`, `ResolutorEmpresaActual`.
- G2 Las tareas programadas recorren las empresas y fijan el contexto de cada una antes de tocar su base (assumed: confirmar en cada tarea).
- G3 Las claves y secretos llegan por variables de entorno, no del repositorio. Enforced: `PropiedadesSeguridad`.
