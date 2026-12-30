# plataforma/aprovisionamiento-empresas Specification

## Purpose
Permite que una empresa se registre en la plataforma y reciba automáticamente su propia base de datos, lista para usar según su plan y rubro, y gobierna el ciclo de vida de la empresa durante la prueba y la suscripción.

## Requirements

### Requirement: Registro de empresa
El sistema SHALL permitir registrar una empresa con razón social, RUC, tipo de contribuyente (RUC 10 persona natural o RUC 20 persona jurídica), rubro, datos de contacto y el usuario administrador inicial. El RUC MUST tener 11 dígitos, empezar en 10 o 20 y no pertenecer a otra empresa con el RUC verificado que no esté ELIMINADA.

#### Scenario: Registro válido
- **WHEN** se envía un registro con RUC 20123456789, rubro "ferretería" y un correo de administrador válido
- **THEN** el sistema crea la empresa en estado PENDIENTE y devuelve su identificador y un token para consultar el estado del registro

#### Scenario: RUC duplicado
- **WHEN** se envía un registro con un RUC que ya pertenece a otra empresa con el RUC verificado
- **THEN** el sistema rechaza el registro con un error de conflicto y no crea nada

#### Scenario: RUC registrado por otro sin verificar
- **WHEN** se envía un registro público con un RUC que solo tiene otra empresa registrada desde el formulario público y todavía sin verificar
- **THEN** el sistema acepta el registro y crea la empresa con el RUC sin verificar

#### Scenario: RUC de una empresa dada de baja
- **WHEN** se envía un registro con el RUC verificado de una empresa DADA_DE_BAJA que todavía está en su plazo de retiro
- **THEN** el sistema rechaza el registro con un error de conflicto y no crea nada

#### Scenario: RUC con formato inválido
- **WHEN** se envía un RUC de 10 dígitos o que empieza en 15
- **THEN** el sistema rechaza el registro con un error de validación que indica el campo RUC

### Requirement: Plan de prueba
Toda empresa registrada sin plan pagado SHALL recibir el plan de prueba configurado en la plataforma, con una fecha de vencimiento calculada a partir de la duración del plan de prueba.

#### Scenario: Asignación de prueba
- **WHEN** se registra una empresa y la duración de prueba configurada es 30 días
- **THEN** la empresa queda con el plan de prueba y vencimiento 30 días después de la fecha de activación

### Requirement: Creación automática de la base de datos de la empresa
Al registrarse una empresa, el sistema SHALL crear una base de datos exclusiva para ella, aplicar todas las migraciones vigentes y cargar los datos semilla de su rubro y plan, sin intervención manual. La empresa SHALL pasar a ACTIVA solo cuando todo lo anterior terminó con éxito.

#### Scenario: Aprovisionamiento exitoso
- **WHEN** termina el aprovisionamiento de una empresa recién registrada
- **THEN** existe una base de datos solo para esa empresa con el esquema en la última versión, los parámetros semilla de su rubro, los módulos de su plan y el usuario administrador, y la empresa queda ACTIVA

#### Scenario: Falla durante el aprovisionamiento
- **WHEN** una migración falla al aprovisionar una empresa
- **THEN** la empresa queda en estado ERROR_APROVISIONAMIENTO, el error queda registrado y el aprovisionamiento puede reintentarse sin duplicar datos

### Requirement: Cola de aprovisionamiento con prioridad
Los aprovisionamientos SHALL procesarse en una cola asíncrona donde las empresas con plan pagado o marcadas como prioritarias se atienden antes que las de prueba, y el estado del aprovisionamiento SHALL ser consultable.

#### Scenario: Prioridad de plan pagado
- **WHEN** hay en cola una empresa de prueba registrada antes que una empresa con plan pagado
- **THEN** el sistema aprovisiona primero la empresa con plan pagado

#### Scenario: Consulta de estado
- **WHEN** el administrador consulta el estado de su registro con su token mientras está en cola
- **THEN** el sistema responde EN_PROCESO junto con la fecha de registro

### Requirement: Ciclo de vida de la empresa
El sistema SHALL manejar los estados PENDIENTE, ACTIVA, SUSPENDIDA, VENCIDA, ERROR_APROVISIONAMIENTO, DADA_DE_BAJA y ELIMINADA. Solo las empresas ACTIVA SHALL operar. VENCIDA y SUSPENDIDA MUST conservar sus datos para consultarlos y exportarlos; DADA_DE_BAJA, solo durante su plazo de retiro; ELIMINADA MUST NOT ser accesible. Suspender, reactivar, dar de baja y revertir una baja MUST exigir motivo, y cada cambio de estado SHALL quedar en el historial.

#### Scenario: Vencimiento de prueba
- **WHEN** llega la fecha de vencimiento de la prueba y la empresa no contrató un plan
- **THEN** la empresa pasa a VENCIDA y cualquier operación de escritura devuelve un error que indica que la suscripción venció

#### Scenario: Reactivación
- **WHEN** un operador registra el pago de un plan pagado de una empresa VENCIDA
- **THEN** la empresa vuelve a ACTIVA sin pérdida de datos

#### Scenario: Cambio de estado en el historial
- **WHEN** un operador suspende una empresa con motivo "Pedido del cliente"
- **THEN** el historial de la empresa registra el paso de ACTIVA a SUSPENDIDA con el motivo y el operador

#### Scenario: Empresa eliminada inaccesible
- **WHEN** un usuario intenta seleccionar una empresa ELIMINADA
- **THEN** el sistema responde 403 EMPRESA_NO_ACTIVA

#### Scenario: Mantenimiento sin cambio de estado
- **WHEN** se restaura un respaldo de una empresa ACTIVA
- **THEN** la empresa responde 503 EMPRESA_EN_MANTENIMIENTO mientras dura la restauración y sigue ACTIVA al terminar

### Requirement: Aislamiento de datos entre empresas
Los datos de una empresa MUST ser accesibles solo con credenciales que tengan acceso a esa empresa; ninguna operación SHALL leer o escribir datos de otra empresa.

#### Scenario: Intento de acceso cruzado
- **WHEN** un usuario autenticado en la empresa A solicita un producto usando el identificador de un producto de la empresa B
- **THEN** el sistema responde que el recurso no existe y no revela datos de la empresa B

### Requirement: Vencimiento y reactivación por la suscripción
Toda empresa ACTIVA SHALL pasar a VENCIDA al día siguiente del fin de su prueba, o al día siguiente del fin del período de gracia en un plan pagado. Una empresa VENCIDA SHALL volver a ACTIVA cuando se registra un pago que cubre desde hoy o se extiende su prueba.

#### Scenario: Vencimiento de plan pagado tras la gracia
- **WHEN** el período de una empresa con plan pagado terminó hace más días que `DIAS_GRACIA` sin un pago nuevo
- **THEN** la empresa pasa a VENCIDA y el historial registra el vencimiento

#### Scenario: Empresas con plan pagado sin vencimiento
- **WHEN** se aplica la migración de este cambio a una empresa ACTIVA con plan pagado y sin fecha de vencimiento
- **THEN** la empresa recibe una suscripción mensual de su plan cuyo período termina 30 días después de la migración

### Requirement: Captcha en el registro público
El registro público de empresas SHALL exigir un token de captcha de Cloudflare Turnstile, verificado en el servidor antes de crear nada. Sin token, con uno inválido o ya usado, MUST responder 400 `CAPTCHA_INVALIDO`. Si el verificador no responde, 503 `CAPTCHA_NO_DISPONIBLE`. Si falta la clave del captcha, 503 `CAPTCHA_NO_CONFIGURADO`, salvo que el parámetro global `CAPTCHA_OBLIGATORIO` sea falso. La clave pública SHALL poder consultarse sin autenticación.

#### Scenario: Registro sin captcha
- **WHEN** se envía un registro válido sin token de captcha
- **THEN** el sistema responde 400 `CAPTCHA_INVALIDO` y no crea la cuenta, la empresa ni el trabajo de aprovisionamiento

#### Scenario: Verificador caído
- **WHEN** el servicio de Turnstile no responde al verificar el token de un registro
- **THEN** el sistema responde 503 `CAPTCHA_NO_DISPONIBLE` y no crea nada

#### Scenario: Entorno de desarrollo sin captcha
- **WHEN** la plataforma no tiene la clave de Turnstile, `CAPTCHA_OBLIGATORIO` es falso y se envía un registro válido sin token
- **THEN** el registro se acepta y la empresa queda PENDIENTE

#### Scenario: Clave pública para el formulario
- **WHEN** un visitante sin sesión consulta la configuración del registro
- **THEN** recibe la clave pública de Turnstile, o un valor vacío si no está configurada

### Requirement: Tope diario de registros públicos
El registro público SHALL respetar un tope global de empresas registradas por esa vía en las últimas 24 horas, configurable con el parámetro global `REGISTROS_PUBLICOS_POR_DIA` (por defecto 50). Al alcanzarlo, MUST responder 429 `DEMASIADOS_REGISTROS` con `Retry-After` y no crear nada. El tope MUST respetarse con registros en paralelo. Las empresas que registran los operadores desde la plataforma no exigen captcha ni cuentan para el tope.

#### Scenario: Tope diario alcanzado
- **WHEN** `REGISTROS_PUBLICOS_POR_DIA` es 50, ya hubo 50 registros públicos en las últimas 24 horas y llega otro con un captcha válido
- **THEN** el sistema responde 429 `DEMASIADOS_REGISTROS` con `Retry-After` y no crea nada

#### Scenario: Registros en paralelo cerca del tope
- **WHEN** faltan 2 registros para el tope y llegan 10 registros válidos a la vez
- **THEN** se crean exactamente 2 empresas y los otros 8 reciben 429 `DEMASIADOS_REGISTROS`

#### Scenario: Registro desde la plataforma
- **WHEN** el tope diario está alcanzado y un operador VENTAS registra una empresa desde la plataforma
- **THEN** la empresa se crea sin captcha y no cuenta para el tope

### Requirement: RUC verificado
Una empresa registrada desde el formulario público SHALL quedar con el RUC sin verificar. Una empresa registrada por un operador SHALL quedar con el RUC verificado. Entre las empresas que no están ELIMINADA, MUST existir a lo sumo una con un mismo RUC verificado.

#### Scenario: Registro desde la plataforma
- **WHEN** un operador VENTAS registra una empresa con un RUC que nadie tiene verificado
- **THEN** la empresa queda con el RUC verificado

#### Scenario: Empresas registradas antes del cambio
- **WHEN** se aplica la migración del cambio sobre empresas que ya existían
- **THEN** todas quedan con el RUC verificado

### Requirement: Verificación del RUC por un operador
Un operador ADMIN o VENTAS SHALL poder marcar como verificado el RUC de una empresa. Si otra empresa que no está ELIMINADA ya tiene ese RUC verificado, el sistema MUST responder 409 `RUC_VERIFICADO_EN_OTRA` y no cambiar nada. Un operador SOPORTE MUST recibir 403.

#### Scenario: Verificar al dueño legítimo
- **WHEN** dos empresas sin verificar tienen el RUC 20123456789 y un operador VENTAS verifica el RUC de una de ellas
- **THEN** esa empresa queda con el RUC verificado y un nuevo registro con ese RUC responde conflicto

#### Scenario: RUC ya verificado en otra empresa
- **WHEN** un operador ADMIN intenta verificar el RUC de una empresa cuyo RUC ya está verificado en otra empresa ACTIVA
- **THEN** el sistema responde 409 `RUC_VERIFICADO_EN_OTRA`

#### Scenario: Soporte intenta verificar
- **WHEN** un operador SOPORTE intenta verificar el RUC de una empresa
- **THEN** el sistema responde 403

### Requirement: RUC repetidos para revisión
La plataforma SHALL listar a los operadores los RUC que comparten dos o más empresas que no están ELIMINADA, con cada empresa, su razón social, su estado, su fecha de registro y si su RUC está verificado.

#### Scenario: Dos registros del mismo RUC
- **WHEN** dos empresas sin verificar se registraron con el RUC 20123456789 y un operador consulta los RUC repetidos
- **THEN** la lista incluye ese RUC con las dos empresas y ambas sin verificar

### Requirement: Token de consulta del estado del registro
El registro público SHALL devolver un token aleatorio para consultar el estado de ese registro. La consulta MUST exigir el token en la cabecera `X-Token-Registro`. Sin token, con uno que no corresponde a la empresa o pasadas 24 horas desde que la empresa quedó activa, MUST responder 404 igual que para una empresa inexistente.

#### Scenario: Consulta sin token
- **WHEN** alguien consulta `GET /api/v1/registro/{empresaId}/estado` con el identificador de una empresa existente y sin la cabecera `X-Token-Registro`
- **THEN** el sistema responde 404

#### Scenario: Token de otra empresa
- **WHEN** alguien consulta el estado de la empresa A con el token que recibió al registrar la empresa B
- **THEN** el sistema responde 404

#### Scenario: Empresa activa hace más de un día
- **WHEN** el administrador consulta con su token el estado de una empresa que quedó ACTIVA hace 25 horas
- **THEN** el sistema responde 404

### Requirement: Respuesta del estado del registro
La consulta del estado del registro SHALL responder solo `EN_PROCESO` mientras la empresa espera o se aprovisiona, `LISTA` cuando el aprovisionamiento terminó y `FALLIDA` cuando falló. La respuesta MUST NOT incluir el estado de vida de la empresa ni el texto del error interno. Con `FALLIDA` SHALL incluir un mensaje genérico.

#### Scenario: Aprovisionamiento fallido
- **WHEN** el administrador consulta con su token el estado de una empresa en ERROR_APROVISIONAMIENTO por un error de migración
- **THEN** el sistema responde `FALLIDA` con un mensaje genérico, sin el texto de la excepción

#### Scenario: Empresa suspendida poco después de activarse
- **WHEN** el administrador consulta con su token el estado de una empresa que quedó ACTIVA hace 3 horas y ya está SUSPENDIDA
- **THEN** el sistema responde `LISTA`

### Requirement: Tope diario por fuente del registro público
El registro público SHALL limitar los registros de las últimas 24 horas desde una misma IP y para un mismo correo de administrador con el parámetro global `REGISTROS_PUBLICOS_POR_FUENTE_DIA` (por defecto 3). La IP MUST contar por su prefijo /64 si es IPv6. El correo MUST contar sin distinguir mayúsculas. Este tope MUST comprobarse antes del tope global y respetarse con registros en paralelo.

#### Scenario: Misma IP en el tope
- **WHEN** `REGISTROS_PUBLICOS_POR_FUENTE_DIA` es 3, ya hubo 3 registros públicos desde la IP 203.0.113.7 en las últimas 24 horas y llega otro desde esa IP con otro correo y un captcha válido
- **THEN** el sistema responde 429 `DEMASIADOS_REGISTROS` con `Retry-After` y no crea nada

#### Scenario: Mismo correo desde otra IP
- **WHEN** ya hubo 3 registros públicos para el correo `dueno@tienda.test` y llega otro para `Dueno@Tienda.test` desde otra IP
- **THEN** el sistema responde 429 `DEMASIADOS_REGISTROS` y no crea nada

#### Scenario: Otra fuente sigue registrando
- **WHEN** la IP 203.0.113.7 alcanzó su tope y llega un registro desde la IP 198.51.100.2 con otro correo, sin que se haya alcanzado el tope global
- **THEN** el sistema crea la empresa

#### Scenario: IPv6 de la misma red /64
- **WHEN** ya hubo 3 registros desde 2001:db8:1:2::10 y llega otro desde 2001:db8:1:2::99
- **THEN** el sistema responde 429 `DEMASIADOS_REGISTROS`

#### Scenario: Registros en paralelo de una misma fuente
- **WHEN** a una IP le falta 1 registro para su tope y llegan 5 registros válidos a la vez desde esa IP
- **THEN** se crea exactamente 1 empresa y los otros 4 reciben 429 `DEMASIADOS_REGISTROS`

### Requirement: Huellas de la fuente de un registro público
Una empresa registrada desde el formulario público SHALL guardar solo la huella SHA-256 de la clave de la IP y del correo normalizado, nunca la IP ni el correo en claro para este fin. Las huellas de registros de más de 24 horas MUST borrarse en el siguiente registro público. Las empresas que registra un operador MUST quedar sin huellas y no contar para este tope.

#### Scenario: Huellas antiguas
- **WHEN** una empresa se registró por el formulario público hace más de 24 horas y llega un nuevo registro público
- **THEN** las huellas de esa empresa quedan vacías

#### Scenario: Registro desde la plataforma
- **WHEN** la IP del operador alcanzó el tope por fuente y el operador registra una empresa desde la plataforma
- **THEN** la empresa se crea sin huellas y no cuenta para el tope por fuente

### Requirement: Acceso del administrador en el registro desde la plataforma
Al registrar una empresa desde la plataforma con un correo de administrador sin cuenta, el operador SHALL elegir la entrega del primer acceso: `CORREO` (por defecto), que envía un enlace, o `PANTALLA`, que devuelve una clave temporal en la respuesta. El operador MUST NOT fijar la clave: si la solicitud trae una, el sistema la ignora. El registro público SHALL seguir recibiendo la clave que elige la persona.

#### Scenario: Empresa nueva con administrador nuevo
- **WHEN** un operador VENTAS registra una empresa con entrega `PANTALLA` y el administrador "ana@ejemplo.pe", que no tiene cuenta
- **THEN** la empresa queda PENDIENTE y la respuesta incluye la clave temporal de Ana y su vencimiento

#### Scenario: Entrega por correo
- **WHEN** un operador VENTAS registra una empresa sin indicar la entrega y el administrador no tiene cuenta
- **THEN** el administrador recibe el enlace en su correo y la respuesta indica que se envió, sin la clave ni el enlace

#### Scenario: Plataforma sin correo
- **WHEN** se pide la entrega `CORREO` y la plataforma no tiene correo saliente configurado
- **THEN** el sistema responde 422 `CORREO_NO_CONFIGURADO` y no crea la empresa ni la cuenta

#### Scenario: Correo que no se pudo enviar
- **WHEN** el servidor de correo falla al enviar el enlace
- **THEN** la empresa queda registrada, la respuesta indica que el correo no se envió y un ADMIN puede generar otro acceso

#### Scenario: Clave enviada por el operador
- **WHEN** la solicitud del operador incluye una clave para el administrador y la entrega `PANTALLA`
- **THEN** el sistema la ignora, genera una clave temporal y la clave enviada no sirve para entrar

#### Scenario: Registro público sin cambios
- **WHEN** una persona registra su empresa desde el formulario público con su contraseña
- **THEN** entra con esa contraseña, sin clave temporal

### Requirement: Administrador que ya tiene cuenta
Si el correo del administrador ya tiene una cuenta activa, con el correo verificado o creada por la plataforma, el registro desde la plataforma SHALL dejarla como administradora sin pedir ni generar una clave. Si es una cuenta del registro público sin verificar, MUST responder 409 `CORREO_NO_VERIFICADO`; si está desactivada, 409 `CUENTA_INACTIVA`. En esos dos casos no se crea nada.

#### Scenario: Segunda empresa del mismo cliente
- **WHEN** un operador registra otra empresa para una administradora que el equipo registró antes y que ya creó su contraseña
- **THEN** la empresa se registra sin clave temporal en la respuesta y ella ve ambas empresas al entrar con su contraseña

#### Scenario: Cuenta del registro público sin verificar
- **WHEN** un operador registra una empresa con el correo de una cuenta creada en el formulario público que nunca verificó su correo
- **THEN** el sistema responde 409 `CORREO_NO_VERIFICADO` y no crea la empresa

#### Scenario: Segunda empresa con la clave todavía pendiente
- **WHEN** un operador registra otra empresa para una administradora que aún no creó su contraseña
- **THEN** la empresa se registra, la respuesta no trae otra clave y la clave temporal anterior sigue sirviendo hasta su vencimiento
