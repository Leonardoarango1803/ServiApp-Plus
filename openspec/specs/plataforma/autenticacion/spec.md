# plataforma/autenticacion Specification

## Purpose
Identifica a los usuarios, establece con qué empresa trabajan en cada sesión y controla qué pueden hacer mediante roles y permisos, como componente separable del resto del backend.

## Requirements

### Requirement: Inicio de sesión
El sistema SHALL autenticar usuarios por correo y contraseña y devolver un token de acceso de corta duración. El token de renovación MUST entregarse solo en una cookie que la página no pueda leer, limitada a las rutas de sesión y al mismo sitio, y MUST NOT aparecer en la respuesta. Las contraseñas MUST almacenarse con un hash adaptativo y nunca en texto plano.

#### Scenario: Credenciales válidas
- **WHEN** un usuario envía correo y contraseña correctos
- **THEN** el sistema devuelve un token de acceso y la lista de empresas a las que pertenece, y entrega el token de renovación en la cookie

#### Scenario: Credenciales inválidas
- **WHEN** un usuario envía una contraseña incorrecta
- **THEN** el sistema responde no autorizado con un mensaje genérico que no revela si el correo existe, y no entrega ninguna cookie

#### Scenario: Entrar sobre otra sesión
- **WHEN** alguien entra en un navegador que todavía tiene la cookie de otra sesión
- **THEN** el sistema cierra esa sesión y entrega la cookie de la nueva

### Requirement: Selección de empresa
Un usuario con acceso a varias empresas SHALL elegir una; el token resultante MUST identificar a esa empresa y todas las operaciones de negocio SHALL ejecutarse sobre la base de esa empresa.

#### Scenario: Usuario con dos empresas
- **WHEN** un usuario que pertenece a las empresas A y B selecciona B
- **THEN** recibe un token asociado a B y sus consultas devuelven solo datos de B

#### Scenario: Empresa ajena
- **WHEN** un usuario intenta seleccionar una empresa a la que no pertenece
- **THEN** el sistema responde acceso denegado

### Requirement: Renovación y cierre de sesión
El sistema SHALL renovar el token de acceso con el token de renovación de la cookie y SHALL invalidarlo y borrar la cookie al cerrar sesión. Cada token de renovación MUST usarse una sola vez, también si llega dos veces a la vez.

#### Scenario: Renovación reutilizada
- **WHEN** se presenta un token de renovación que ya fue usado
- **THEN** el sistema lo rechaza, invalida todas las sesiones derivadas de él y borra la cookie

#### Scenario: Dos renovaciones a la vez
- **WHEN** llegan a la vez dos renovaciones con el mismo token
- **THEN** el sistema acepta a lo sumo una y responde 401 a la otra

#### Scenario: Cierre de sesión
- **WHEN** un usuario cierra sesión y luego intenta renovar con el mismo token
- **THEN** el sistema responde no autorizado

#### Scenario: Cierre y renovación a la vez
- **WHEN** un usuario cierra sesión mientras otra pestaña la renueva
- **THEN** ningún token de renovación de esa sesión sigue sirviendo

#### Scenario: Renovar sin cookie
- **WHEN** se pide renovar sin la cookie, aunque el token venga en el cuerpo
- **THEN** el sistema responde 401

#### Scenario: Pedido desde otra página
- **WHEN** el navegador indica que la renovación o el cierre lo pide otra página, aunque sea de un subdominio
- **THEN** el sistema responde prohibido y no gasta, no cierra ni borra la sesión

### Requirement: Protección contra fuerza bruta
El sistema SHALL bloquear temporalmente una cuenta después de un número configurable de intentos fallidos consecutivos y SHALL limitar la tasa de intentos por dirección IP. En el inicio de sesión, una cuenta bloqueada MUST rechazarse con la misma respuesta 401 genérica que una clave equivocada o un correo sin cuenta, sin comprobar la clave.

#### Scenario: Bloqueo temporal
- **WHEN** una cuenta acumula 5 intentos fallidos consecutivos con el límite configurado en 5
- **THEN** los siguientes intentos se rechazan durante el tiempo de bloqueo configurado, aun con la contraseña correcta

#### Scenario: Cuenta bloqueada indistinguible de un correo sin cuenta
- **WHEN** alguien hace 6 intentos de inicio de sesión con claves equivocadas contra un correo con cuenta y 6 contra un correo sin cuenta, con el límite configurado en 5
- **THEN** los 12 intentos responden 401 con el mismo código y el mismo mensaje "Credenciales inválidas"

### Requirement: Roles y permisos por empresa
Cada empresa SHALL definir roles compuestos por permisos con formato módulo:acción (por ejemplo VENTAS:CREAR, INVENTARIO:VER) y asignarlos a sus usuarios. Toda operación protegida MUST verificar el permiso además del acceso efectivo al módulo.

#### Scenario: Permiso faltante
- **WHEN** un usuario con rol "Cajero" sin permiso INVENTARIO:AJUSTAR intenta registrar un ajuste de inventario
- **THEN** el sistema responde acceso denegado

#### Scenario: Rol administrador inicial
- **WHEN** se aprovisiona una empresa
- **THEN** su usuario administrador tiene un rol con todos los permisos de los módulos contratados

### Requirement: Gestión de usuarios de la empresa
El administrador de la empresa SHALL poder invitar, desactivar y cambiar roles de usuarios de su empresa. Invitar MUST crear una membresía PENDIENTE que solo se activa al aceptar la invitación desde el enlace enviado al correo invitado; quien invita MUST NOT fijar la clave de nadie. Desactivar un usuario MUST impedir nuevos inicios de sesión en esa empresa sin afectar su acceso a otras empresas.

#### Scenario: Usuario desactivado
- **WHEN** el administrador de la empresa A desactiva a un usuario que también pertenece a B
- **THEN** el usuario ya no puede seleccionar A pero sí puede seguir trabajando en B

#### Scenario: Invitar un correo sin cuenta
- **WHEN** el administrador de la empresa A invita a "ana@ejemplo.pe", que no tiene cuenta, con el rol "Cajero"
- **THEN** el sistema responde con el usuario en estado PENDIENTE, envía a ese correo un enlace de aceptación y la cuenta creada no permite iniciar sesión con ninguna clave hasta que se acepte

#### Scenario: Invitar una cuenta que ya existe
- **WHEN** el administrador de la empresa B invita un correo que ya tiene cuenta y pertenece a la empresa A
- **THEN** el usuario aparece PENDIENTE en B, se envía el enlace al correo y el usuario no puede seleccionar B hasta aceptar

#### Scenario: Clave temporal enviada por quien invita
- **WHEN** el administrador envía una invitación que incluye el campo `claveTemporal`
- **THEN** el sistema ignora ese campo y ninguna cuenta recibe esa clave

#### Scenario: Activar una invitación sin aceptar
- **WHEN** el administrador intenta activar con el cambio de estado a un usuario PENDIENTE
- **THEN** el sistema responde 409 indicando que la invitación no fue aceptada

#### Scenario: Desactivar a un usuario con la invitación pendiente
- **WHEN** el administrador intenta desactivar con el cambio de estado a un usuario PENDIENTE
- **THEN** el sistema responde 409 `INVITACION_PENDIENTE`, indica que debe cancelar la invitación, y el enlace enviado no cambia

#### Scenario: Reenviar y cancelar una invitación
- **WHEN** el administrador reenvía la invitación de un usuario PENDIENTE y luego la cancela
- **THEN** el reenvío invalida el enlace anterior y envía uno nuevo, y la cancelación invalida el nuevo y quita al usuario de la empresa

#### Scenario: Plataforma sin correo configurado
- **WHEN** el administrador invita a un usuario y la plataforma no tiene correo saliente configurado
- **THEN** el sistema responde 422 `CORREO_NO_CONFIGURADO` y no crea la cuenta ni la membresía

#### Scenario: Límite de usuarios del plan
- **WHEN** el plan permite 3 usuarios y la empresa tiene 2 activos y 1 PENDIENTE
- **THEN** una nueva invitación responde con el error de límite del plan

### Requirement: Aceptación de invitaciones
El enlace de invitación SHALL ser de un solo uso, vencer a las 72 horas por defecto (configurable) y servir solo para la empresa y el correo invitados. Aceptarlo SHALL activar la membresía. Si la cuenta es nueva o su correo nunca se verificó, aceptar MUST exigir una clave nueva, cerrar todas las sesiones previas de la cuenta y marcar su correo como verificado. El sistema MUST guardar solo una huella del token, nunca el token.

#### Scenario: Cuenta nueva acepta
- **WHEN** Ana abre el enlace de su invitación dentro de las 72 horas y envía la aceptación con la clave que ella elige
- **THEN** su membresía en la empresa queda activa, su correo queda verificado y puede iniciar sesión con esa clave y seleccionar la empresa

#### Scenario: Cuenta creada por otra empresa con una clave ajena
- **WHEN** una cuenta cuyo correo nunca se verificó acepta la invitación de la empresa B y envía una clave nueva
- **THEN** la clave anterior deja de servir, se cierran todas sus sesiones abiertas, el correo queda verificado y solo la clave nueva da acceso a B

#### Scenario: Aceptación sin clave de una cuenta sin verificar
- **WHEN** se acepta la invitación de una cuenta con el correo sin verificar sin enviar una clave nueva
- **THEN** el sistema responde 400 indicando el campo clave y la membresía sigue PENDIENTE

#### Scenario: Cuenta verificada acepta
- **WHEN** una cuenta con el correo ya verificado acepta la invitación de otra empresa sin enviar clave
- **THEN** su membresía queda activa y su clave y sus sesiones no cambian

#### Scenario: Enlace vencido o usado
- **WHEN** se envía la aceptación con un token vencido, ya usado, reemplazado por un reenvío o cancelado
- **THEN** el sistema responde 410 `INVITACION_NO_VIGENTE` y no cambia nada

#### Scenario: Token desconocido
- **WHEN** se envía la aceptación con un token que no corresponde a ninguna invitación
- **THEN** el sistema responde 410 `INVITACION_NO_VIGENTE`, igual que con un token vencido

### Requirement: Bloqueo compartido con el registro público
Los intentos fallidos con la clave de una cuenta existente MUST contar para el mismo bloqueo temporal en el inicio de sesión y en el registro público de una empresa, y una cuenta bloqueada MUST rechazarse en ambos. El registro público MUST responder 423 `CUENTA_BLOQUEADA` y el inicio de sesión la respuesta 401 genérica. El contador MUST actualizarse sin perder intentos hechos en paralelo.

#### Scenario: Registro con la clave equivocada de una cuenta existente
- **WHEN** alguien envía `POST /api/v1/registro` cinco veces con el correo de una cuenta existente y claves incorrectas, con el límite configurado en 5
- **THEN** la cuenta queda bloqueada, un sexto intento de registro responde 423 `CUENTA_BLOQUEADA` aunque la clave sea correcta y sin crear la empresa, y un inicio de sesión con la clave correcta responde 401

#### Scenario: Registro con la clave correcta de una cuenta existente
- **WHEN** el dueño de una cuenta no bloqueada registra una empresa nueva con su correo y su clave
- **THEN** el registro se acepta, la empresa queda PENDIENTE con esa cuenta como administrador y el contador de intentos fallidos de la cuenta vuelve a cero

#### Scenario: Intentos en paralelo
- **WHEN** llegan a la vez 20 intentos fallidos contra la misma cuenta con el límite configurado en 5
- **THEN** la cuenta queda bloqueada y el contador registra todos los intentos

### Requirement: Límite por IP en las rutas públicas de cuentas
El límite de solicitudes por dirección IP SHALL aplicarse a las rutas de autenticación, a la aceptación de invitaciones y al registro público de empresas, y MUST decidirse sobre la ruta normalizada que resuelve el enrutador, de modo que una ruta codificada no lo evite.

#### Scenario: Límite por IP en el registro público
- **WHEN** una misma dirección IP supera el límite de solicitudes por minuto contra `POST /api/v1/registro`
- **THEN** las solicitudes siguientes de esa IP responden 429 `DEMASIADAS_SOLICITUDES` sin llegar al registro

#### Scenario: Ruta codificada
- **WHEN** una IP que ya superó su límite envía `POST /api/v1/auth/%73esiones` o `POST /api/v1/registr%6F`
- **THEN** el sistema responde 429 igual que con la ruta sin codificar

### Requirement: Permisos reservados de la plataforma
Un rol de empresa MUST contener solo permisos que existan en el catálogo de módulos de la plataforma y MUST NOT contener permisos del módulo reservado `PLATAFORMA`. Las autoridades de la plataforma SHALL derivarse solo de la cuenta de operador, nunca de los permisos de una empresa, y el catálogo MUST NOT admitir un módulo con el código `PLATAFORMA`.

#### Scenario: Rol con un permiso de la plataforma
- **WHEN** un usuario con CONFIGURACION:ROLES crea o actualiza un rol con el permiso `PLATAFORMA:ADMIN`
- **THEN** el sistema responde 400 indicando el campo permisos y no guarda el rol

#### Scenario: Rol con un permiso fuera del catálogo
- **WHEN** un usuario con CONFIGURACION:ROLES crea un rol con el permiso `VENTAS:BORRAR_TODO`, que no existe en el catálogo de módulos
- **THEN** el sistema responde 400 indicando el campo permisos y no guarda el rol

#### Scenario: Operador con un permiso de plataforma en su empresa
- **WHEN** un operador SOPORTE que tiene en su empresa un rol con el permiso `PLATAFORMA:ADMIN`, guardado antes de esta regla, selecciona esa empresa y llama a una ruta de plataforma reservada a ADMIN
- **THEN** el sistema responde 403, porque su token solo lleva la autoridad de su rol de operador

#### Scenario: Módulo con el código reservado
- **WHEN** un ADMIN de la plataforma intenta crear en el catálogo un módulo con código `PLATAFORMA`
- **THEN** el sistema responde 400 indicando el campo codigo

### Requirement: Nombre de una invitación pendiente
Mientras una invitación está pendiente, la empresa que invita SHALL ver el nombre que escribió al invitar, y MUST NOT ver el nombre guardado en una cuenta que ya existía. Al aceptar la invitación, la empresa SHALL ver el nombre de la cuenta.

#### Scenario: Invitar una cuenta con otro nombre
- **WHEN** el administrador de la empresa B invita como "Ana" un correo cuya cuenta existente se llama "Ana María Torres"
- **THEN** la respuesta de la invitación y la lista de usuarios de B muestran "Ana" en estado PENDIENTE

#### Scenario: Invitación aceptada
- **WHEN** la persona acepta la invitación del escenario anterior
- **THEN** la lista de usuarios de B muestra "Ana María Torres" en estado ACTIVO

### Requirement: Versión de la membresía
Cada membresía SHALL tener una versión, y el token de acceso de una empresa MUST llevar la versión vigente al emitirse. La versión MUST subir al desactivar o reactivar la membresía, al cambiar los roles del usuario y al editar los permisos de un rol que el usuario tiene o eliminar ese rol.

#### Scenario: Cambio de roles
- **WHEN** el administrador cambia los roles de un usuario con membresía en versión 3
- **THEN** la membresía queda en versión 4

#### Scenario: Edición de un rol compartido
- **WHEN** el administrador quita un permiso al rol "Cajero", que tienen dos usuarios
- **THEN** la versión de la membresía de ambos usuarios sube

### Requirement: Membresía vigente en cada solicitud
Cada solicitud con un token de empresa SHALL comprobar que la membresía del usuario en esa empresa siga activa y con la versión del token. Si no, MUST responder 401 aunque el token no haya vencido. El cambio MUST notarse en la siguiente solicitud una vez confirmado. Los tokens de soporte no tienen membresía y siguen su propio control.

#### Scenario: Usuario desactivado con el token vigente
- **WHEN** el administrador desactiva a un usuario y ese usuario registra una venta con su token emitido hace 2 minutos
- **THEN** el sistema responde 401 y no registra la venta

#### Scenario: Usuario con menos roles
- **WHEN** el administrador le quita a un usuario el rol con el permiso INVENTARIO:AJUSTAR y el usuario registra un ajuste con su token anterior
- **THEN** el sistema responde 401 y no registra el ajuste

#### Scenario: Renovación con los permisos nuevos
- **WHEN** el usuario del escenario anterior renueva su sesión
- **THEN** recibe un token con la versión nueva y sin INVENTARIO:AJUSTAR, y ese token sí funciona en las rutas que sus permisos actuales permiten

#### Scenario: Token sin versión
- **WHEN** un usuario usa un token emitido antes de existir la versión y su membresía no cambió desde entonces
- **THEN** el token funciona hasta su vencimiento

### Requirement: Fin de las sesiones al desactivar una membresía
Desactivar la membresía de un usuario en una empresa MUST revocar sus tokens de renovación emitidos para esa empresa. Sus sesiones en otras empresas MUST NOT verse afectadas.

#### Scenario: Renovar tras la desactivación
- **WHEN** el administrador de la empresa A desactiva a un usuario y ese usuario intenta renovar un token de renovación emitido para A
- **THEN** el sistema responde 401

#### Scenario: Sesión en otra empresa
- **WHEN** el mismo usuario renueva un token de renovación emitido para la empresa B
- **THEN** la renovación funciona

### Requirement: Última persona administradora de la empresa
Una empresa que tiene una persona administradora activa MUST conservar al menos una. Una persona administradora activa es la que tiene el rol de sistema Administrador y una membresía activa; las invitaciones pendientes y las personas desactivadas no cuentan. Toda operación que quite esa condición a la última SHALL responder 409 `ULTIMO_ADMINISTRADOR` y no cambiar nada, también cuando dos operaciones ocurren a la vez.

#### Scenario: Quitar el rol a la única administradora
- **WHEN** se cambian los roles de la única persona administradora activa a solo "Cajero"
- **THEN** el sistema responde 409 `ULTIMO_ADMINISTRADOR` y la persona conserva sus roles

#### Scenario: Desactivar a la única administradora
- **WHEN** la única persona administradora activa se desactiva a sí misma
- **THEN** el sistema responde 409 `ULTIMO_ADMINISTRADOR` y conserva su acceso y sus sesiones

#### Scenario: La otra administradora está pendiente
- **WHEN** la empresa tiene una administradora activa y otra invitada que aún no acepta, y se intenta desactivar a la activa
- **THEN** el sistema responde 409 `ULTIMO_ADMINISTRADOR`

#### Scenario: Queda otra administradora activa
- **WHEN** la empresa tiene dos administradoras activas y una le quita el rol a la otra
- **THEN** el cambio se guarda

#### Scenario: Dos administradoras se desactivan a la vez
- **WHEN** las dos únicas administradoras activas se desactivan una a la otra al mismo tiempo
- **THEN** solo una operación se guarda, la otra es rechazada y la empresa conserva una administradora activa

### Requirement: Asignación del rol Administrador
Solo una persona administradora activa SHALL poder invitar con el rol Administrador, darlo, quitarlo, o desactivar o reactivar a quien lo tiene. Cualquier otra persona, aunque tenga CONFIGURACION:USUARIOS, MUST recibir 403 `SOLO_ADMINISTRADOR` sin que nada cambie.

Dar un rol que incluye CONFIGURACION:ROLES, al invitar o al cambiar roles, y reactivar o reenviar la invitación a quien lo tiene, SHALL exigir también una persona administradora activa, porque quien edita roles puede ampliar el suyo. Conservar o quitar ese rol, o desactivar a quien lo tiene, no lo exige.

#### Scenario: Darse un rol que edita roles
- **WHEN** una persona con CONFIGURACION:USUARIOS que no es administradora se asigna, o usa para invitar, un rol que incluye CONFIGURACION:ROLES
- **THEN** el sistema responde 403 `SOLO_ADMINISTRADOR` y nada cambia

#### Scenario: Devolver el acceso a quien edita roles
- **WHEN** esa persona reactiva a alguien que conserva un rol con CONFIGURACION:ROLES, o le reenvía su invitación
- **THEN** el sistema responde 403 `SOLO_ADMINISTRADOR` y nada cambia

#### Scenario: Asignarse el rol
- **WHEN** una persona con CONFIGURACION:USUARIOS que no es administradora se asigna el rol Administrador
- **THEN** el sistema responde 403 `SOLO_ADMINISTRADOR` y sus roles no cambian

#### Scenario: Invitar a una administradora
- **WHEN** esa persona invita un correo con el rol Administrador
- **THEN** el sistema responde 403 `SOLO_ADMINISTRADOR`, no crea la cuenta ni la membresía y no envía ningún correo

#### Scenario: Desactivar a una administradora
- **WHEN** esa persona desactiva a una de las dos administradoras de la empresa
- **THEN** el sistema responde 403 `SOLO_ADMINISTRADOR` y la administradora conserva su acceso

#### Scenario: Reactivar a una administradora
- **WHEN** esa persona reactiva a una administradora que otra administradora desactivó
- **THEN** el sistema responde 403 `SOLO_ADMINISTRADOR` y la persona sigue desactivada

#### Scenario: Asignar otro rol
- **WHEN** esa persona cambia los roles de un cajero a "Almacén"
- **THEN** el cambio se guarda

### Requirement: Borrado de roles
Una persona con CONFIGURACION:ROLES SHALL poder borrar un rol que nadie tiene. Un rol asignado a alguna persona, activa, pendiente o desactivada, MUST NOT borrarse, y el sistema SHALL responder 409 `ROL_EN_USO` con el número de personas. El rol de sistema MUST NOT borrarse. El borrado SHALL quedar en la auditoría con el nombre y los permisos del rol.

#### Scenario: Rol sin personas
- **WHEN** se borra el rol "Vendedor", que nadie tiene
- **THEN** el rol deja de aparecer en la lista, su nombre queda libre y la auditoría registra quién lo borró

#### Scenario: Rol en uso
- **WHEN** se borra el rol "Cajero", que tienen una persona activa y una desactivada
- **THEN** el sistema responde 409 `ROL_EN_USO` indicando 2 personas y el rol no cambia

#### Scenario: Rol de sistema
- **WHEN** se intenta borrar el rol Administrador
- **THEN** el sistema responde 409 y el rol no cambia

#### Scenario: Borrar sin permiso
- **WHEN** una persona que solo tiene CONFIGURACION:USUARIOS intenta borrar un rol
- **THEN** el sistema responde 403

### Requirement: Al menos un rol por persona
Invitar a una persona o cambiar sus roles SHALL exigir al menos un rol. Con una lista vacía, el sistema MUST responder 400 indicando el campo roles y no cambiar nada.

#### Scenario: Invitar sin roles
- **WHEN** se invita un correo con la lista de roles vacía
- **THEN** el sistema responde 400 indicando el campo roles y no crea la cuenta ni la membresía

#### Scenario: Quitar todos los roles
- **WHEN** se cambian los roles de un cajero a una lista vacía
- **THEN** el sistema responde 400 indicando el campo roles y la persona conserva los suyos

### Requirement: Consulta de roles para asignarlos
La lista de roles de la empresa SHALL poder consultarse con CONFIGURACION:ROLES o con CONFIGURACION:USUARIOS. Crear, editar y borrar roles MUST seguir exigiendo CONFIGURACION:ROLES.

#### Scenario: Ver los roles para invitar
- **WHEN** una persona que tiene CONFIGURACION:USUARIOS y no CONFIGURACION:ROLES consulta los roles
- **THEN** recibe la lista de roles con sus permisos

#### Scenario: Crear un rol con el permiso de usuarios
- **WHEN** esa persona intenta crear un rol
- **THEN** el sistema responde 403

#### Scenario: Sin ninguno de los dos permisos
- **WHEN** un cajero sin permisos de configuración consulta los roles
- **THEN** el sistema responde 403

### Requirement: Elegir empresa con la sesión vigente
Elegir empresa SHALL exigir el token de acceso y el token de renovación vigente de la misma persona, usarlo una sola vez y continuar la misma sesión. Un token de acceso MUST NOT bastar para obtener otro token de renovación.

#### Scenario: Token de acceso sin la cookie
- **WHEN** se pide elegir empresa con un token de acceso válido, sin la cookie o con la de otra persona
- **THEN** el sistema responde no autorizado y no entrega ninguna cookie

#### Scenario: Elegir después de salir
- **WHEN** se cierra la sesión y luego se intenta elegir empresa con un token de acceso que aún no vence
- **THEN** el sistema responde no autorizado

#### Scenario: Elegir después de poner una clave nueva
- **WHEN** una persona acepta una invitación con una clave nueva y otra sesión anterior de su cuenta intenta elegir empresa
- **THEN** el sistema responde no autorizado

#### Scenario: Empresa sin acceso
- **WHEN** se elige una empresa a la que la persona no pertenece
- **THEN** el sistema responde prohibido y la sesión sigue sirviendo para elegir otra

### Requirement: Orden entre operaciones de una misma persona
Entrar, elegir empresa, renovar, cambiar la contraseña y cerrar las sesiones de una misma persona MUST ocurrir una después de la otra. Después de cambiar su contraseña o de cerrar todas sus sesiones, ninguna sesión anterior MUST poder renovarse, aunque se estuviera renovando en ese momento. Las operaciones de personas distintas MUST NOT esperarse por este motivo.

#### Scenario: Renovar mientras se cambia la contraseña
- **WHEN** una sesión se renueva a la vez que la persona acepta una invitación con contraseña nueva
- **THEN** esa sesión no puede volver a renovarse

#### Scenario: Renovar mientras se desactiva a un operador
- **WHEN** un operador renueva su sesión a la vez que lo desactivan
- **THEN** no le queda ninguna sesión que pueda renovar, tampoco si después lo activan de nuevo

#### Scenario: Dos personas a la vez
- **WHEN** una persona cambia su contraseña mientras otra renueva su sesión
- **THEN** la segunda no espera a la primera

### Requirement: Cuenta vigente al entregar la sesión
Al entrar, el sistema SHALL comprobar la cuenta otra vez antes de entregar la sesión. Si la contraseña cambió o la cuenta se desactivó mientras tanto, MUST responder como ante credenciales inválidas. Entrar MUST NOT modificar otro dato de la cuenta que su contador de intentos.

#### Scenario: Entrar con la contraseña anterior mientras se cambia
- **WHEN** alguien entra con la contraseña anterior a la vez que se guarda la nueva
- **THEN** recibe credenciales inválidas, la contraseña nueva sirve y la anterior no

#### Scenario: Entrar mientras se desactiva a un operador
- **WHEN** un operador entra a la vez que lo desactivan
- **THEN** su sesión no lleva el rol de operador y su cuenta sigue desactivada

### Requirement: Clave temporal
Una clave temporal SHALL generarla el sistema al azar, con 12 caracteres sin letras ni números que se confundan, y vencer a las 72 horas por defecto (configurable). El sistema MUST mostrarla solo en la respuesta que la crea, guardar únicamente su hash y no escribirla en el log, el historial ni la auditoría.

#### Scenario: Clave que se muestra una sola vez
- **WHEN** un operador registra una empresa, recibe la clave temporal del administrador y luego consulta la ficha y el historial de esa empresa
- **THEN** ninguna de esas consultas devuelve la clave

#### Scenario: Dos claves distintas
- **WHEN** se registran dos empresas con administradores distintos
- **THEN** cada administrador recibe una clave temporal diferente

### Requirement: Enlace para crear la contraseña
El primer acceso entregado por correo SHALL ser un enlace de un solo uso, enviado al correo de la cuenta, que vence con el mismo plazo que una clave temporal. `POST /api/v1/auth/contrasena` SHALL recibir su token y la contraseña nueva, guardarla, cerrar las sesiones de la cuenta y dejar el correo verificado, sin abrir una sesión. El sistema MUST guardar solo una huella del token y MUST NOT mostrarlo a ningún operador.

#### Scenario: Contraseña creada desde el enlace
- **WHEN** la administradora abre el enlace dentro de las 72 horas y envía una contraseña de 12 caracteres
- **THEN** su correo queda verificado e inicia sesión con esa contraseña

#### Scenario: Enlace que ya no sirve
- **WHEN** se envía el token de un enlace vencido, usado, reemplazado por otro o desconocido
- **THEN** el sistema responde 410 `ENLACE_NO_VIGENTE` y no cambia nada

#### Scenario: Contraseña corta con un enlace vigente
- **WHEN** se envía un token vigente con una contraseña de 5 caracteres
- **THEN** el sistema responde 400 indicando el campo y el enlace sigue sirviendo

### Requirement: Inicio de sesión con una clave temporal
Una clave temporal MUST NOT abrir una sesión. Con el correo y la clave temporal correctos, el inicio de sesión SHALL responder 403 `CLAVE_POR_CAMBIAR` si sigue vigente o 403 `CLAVE_TEMPORAL_VENCIDA` si ya venció, sin entregar ningún token. Con una clave equivocada, la respuesta MUST ser la misma 401 genérica de cualquier cuenta.

#### Scenario: Primer ingreso
- **WHEN** el administrador de una empresa nueva inicia sesión con su clave temporal vigente
- **THEN** el sistema responde 403 `CLAVE_POR_CAMBIAR` y no entrega tokens

#### Scenario: Clave temporal vencida
- **WHEN** el administrador inicia sesión con su clave temporal 73 horas después de generada, con el plazo por defecto
- **THEN** el sistema responde 403 `CLAVE_TEMPORAL_VENCIDA` y no entrega tokens

#### Scenario: Clave equivocada en una cuenta pendiente
- **WHEN** alguien inicia sesión con una clave equivocada en una cuenta que todavía tiene clave temporal
- **THEN** el sistema responde 401 con el mensaje "Credenciales inválidas", sin revelar que la cuenta está pendiente

### Requirement: Contraseña propia en el primer ingreso
Una persona con una clave temporal vigente SHALL poder crear su contraseña con `POST /api/v1/auth/clave-inicial`, enviando su correo, la clave temporal y la contraseña nueva, y recibir la misma sesión que en un inicio de sesión. La contraseña nueva MUST tener al menos 8 caracteres, no pasar de 72 bytes y ser distinta de la temporal. Desde ese momento la clave temporal MUST NOT servir.

#### Scenario: Contraseña creada
- **WHEN** el administrador envía su clave temporal vigente y una contraseña nueva de 12 caracteres
- **THEN** recibe un token de acceso, un token de renovación y sus empresas, y desde entonces inicia sesión con su contraseña

#### Scenario: Clave temporal ya usada
- **WHEN** después de crear su contraseña, alguien vuelve a enviar la clave temporal
- **THEN** el sistema responde 401 con el mensaje genérico y la contraseña no cambia

#### Scenario: Contraseña no válida
- **WHEN** el administrador envía una contraseña nueva de 5 caracteres, de 80 o igual a la clave temporal
- **THEN** el sistema responde 400 indicando el campo y la clave temporal sigue sirviendo

#### Scenario: Clave temporal vencida al crear la contraseña
- **WHEN** el administrador envía una clave temporal vencida y una contraseña nueva
- **THEN** el sistema responde 403 `CLAVE_TEMPORAL_VENCIDA` y la contraseña no se crea

#### Scenario: Dos solicitudes a la vez
- **WHEN** llegan dos solicitudes simultáneas con la misma clave temporal y contraseñas distintas
- **THEN** solo una crea la contraseña y la otra responde 401

### Requirement: Protección al crear la contraseña
Los intentos fallidos en `POST /api/v1/auth/clave-inicial` MUST contar para el mismo bloqueo temporal que el inicio de sesión. Una cuenta bloqueada, un correo sin cuenta, una clave equivocada y una cuenta con contraseña propia MUST responder el mismo 401 genérico. La ruta SHALL respetar el límite de solicitudes por IP.

#### Scenario: Bloqueo compartido
- **WHEN** alguien envía 5 claves temporales equivocadas para una cuenta, con el límite configurado en 5
- **THEN** la cuenta queda bloqueada y la clave temporal correcta también responde 401 mientras dure el bloqueo

#### Scenario: Cuenta con contraseña propia
- **WHEN** alguien usa la ruta con el correo y la contraseña vigente de una cuenta que no tiene clave temporal
- **THEN** el sistema responde 401 con el mensaje genérico y la contraseña no cambia

### Requirement: Otros usos de una clave temporal
Una clave temporal MUST NOT servir para registrar una empresa desde el formulario público, que SHALL responder 409 `CLAVE_POR_CAMBIAR`. Si la persona acepta una invitación y elige su contraseña desde el enlace, la clave temporal pendiente MUST dejar de servir.

#### Scenario: Registro público con una clave temporal
- **WHEN** alguien registra una empresa desde el formulario público con el correo de una cuenta pendiente y su clave temporal
- **THEN** el sistema responde 409 `CLAVE_POR_CAMBIAR` y no crea la empresa

#### Scenario: Invitación aceptada con una clave temporal pendiente
- **WHEN** una persona con clave temporal pendiente acepta la invitación de otra empresa y elige su contraseña
- **THEN** inicia sesión con esa contraseña y la clave temporal ya no sirve

### Requirement: Recuperación de la contraseña por correo
Cualquier persona SHALL poder pedir un enlace para restablecer su contraseña con `POST /api/v1/auth/recuperacion` y su correo. Si hay una cuenta activa con ese correo, el sistema SHALL enviarle un enlace de un solo uso que vence en 1 hora por defecto (configurable). La respuesta MUST ser el mismo 202 exista o no la cuenta. Pedir el enlace MUST NOT cambiar la contraseña ni cerrar sesiones. Sin correo saliente configurado, MUST responder 422 `CORREO_NO_CONFIGURADO` para cualquier correo.

#### Scenario: Contraseña olvidada
- **WHEN** una usuaria pide el enlace, lo abre a los 20 minutos y envía una contraseña nueva
- **THEN** inicia sesión con la contraseña nueva y la anterior ya no sirve

#### Scenario: Correo sin cuenta
- **WHEN** alguien pide el enlace con un correo que no tiene cuenta
- **THEN** recibe la misma respuesta 202 que con un correo registrado y no se envía ningún correo

#### Scenario: Enlace vencido
- **WHEN** la usuaria abre el enlace 2 horas después de pedirlo, con el plazo por defecto
- **THEN** el sistema responde 410 `ENLACE_NO_VIGENTE` y su contraseña anterior sigue sirviendo

#### Scenario: Pedido hecho por otra persona
- **WHEN** alguien pide el enlace con el correo de una usuaria que tiene una sesión abierta
- **THEN** su sesión y su contraseña siguen iguales

#### Scenario: Primer acceso vencido
- **WHEN** una administradora cuya clave temporal venció pide el enlace, lo abre y crea su contraseña
- **THEN** inicia sesión con esa contraseña y su acceso figura como `CREADO`

### Requirement: Límite de enlaces de recuperación
El sistema SHALL enviar como máximo 3 enlaces de recuperación por cuenta en una hora (configurable), sin importar quién los pida. En la ruta pública, un pedido que supera el máximo MUST responder el mismo 202 y no enviar nada. Un enlace que no se pudo enviar MUST NOT contar para el máximo ni anular los anteriores. Un enlace enviado MUST anular los de recuperación anteriores de la cuenta y MUST NOT anular su primer acceso pendiente. La ruta SHALL respetar el límite de solicitudes por IP.

#### Scenario: Cuarto pedido en una hora
- **WHEN** alguien pide 4 enlaces para la misma cuenta en una hora
- **THEN** los 4 pedidos responden 202, se envían 3 correos y solo sirve el último enlace enviado

#### Scenario: El correo falla
- **WHEN** una usuaria tiene un enlace sin usar, pide otro y el envío falla
- **THEN** su enlace anterior sigue sirviendo y el pedido fallido no cuenta para el máximo

#### Scenario: Pedido con un primer acceso pendiente
- **WHEN** alguien pide la recuperación con el correo de una administradora que tiene un enlace de primer acceso sin usar
- **THEN** los dos enlaces sirven hasta que ella use uno, y entonces el otro deja de servir

### Requirement: Efectos de restablecer la contraseña
Al restablecer una contraseña con un enlace, el sistema SHALL cerrar todas las sesiones de la cuenta y, si es de un operador, sus accesos de soporte abiertos, quitar su bloqueo por intentos fallidos, dejar su correo verificado, anular sus demás enlaces y enviar a ese correo un aviso del cambio. Un fallo del aviso MUST NOT deshacer el cambio.

#### Scenario: Sesiones abiertas en otros equipos
- **WHEN** una usuaria con sesión abierta en dos equipos restablece su contraseña
- **THEN** ninguna de esas sesiones puede renovarse y recibe un correo que avisa del cambio

#### Scenario: Operador con un acceso de soporte abierto
- **WHEN** un operador SOPORTE con un acceso abierto a una empresa restablece su contraseña
- **THEN** ese acceso deja de servir y la empresa ve que se cerró

#### Scenario: Cuenta bloqueada por intentos
- **WHEN** una cuenta bloqueada por intentos fallidos restablece su contraseña
- **THEN** puede iniciar sesión de inmediato con la contraseña nueva

#### Scenario: Cuenta del registro público
- **WHEN** una cuenta creada en el formulario público, sin verificar, restablece su contraseña
- **THEN** su correo queda verificado y el equipo puede registrarle otra empresa

### Requirement: Ver una invitación antes de aceptarla
Con el enlace de una invitación vigente, el sistema SHALL decir sin iniciar sesión la empresa, el nombre que escribió quien invitó, el correo, los roles, hasta cuándo sirve y si hace falta crear una contraseña. Verla MUST NOT gastarla ni cambiar nada. Una invitación vencida, usada, reemplazada, cancelada o desconocida SHALL responder 410 `INVITACION_NO_VIGENTE`, igual que al aceptarla. La ruta SHALL compartir el límite de solicitudes por IP de las rutas de autenticación.

#### Scenario: Persona sin cuenta
- **WHEN** Brenda, que no tiene cuenta, consulta la invitación de Mercado Don Julio como Cajero
- **THEN** recibe la empresa, su nombre, su correo, el rol Cajero, el vencimiento y que debe crear una contraseña

#### Scenario: Persona con cuenta verificada
- **WHEN** consulta la invitación alguien con una cuenta verificada, que se llama distinto de como escribió quien invitó
- **THEN** recibe que no hace falta contraseña y el nombre que escribió quien invitó, no el de su cuenta

#### Scenario: Consultar y después aceptar
- **WHEN** consulta la invitación dos veces y luego la acepta
- **THEN** las dos consultas responden lo mismo y la invitación queda aceptada

#### Scenario: Invitación que no sirve
- **WHEN** consulta una invitación vencida, otra cancelada y otra que no existe
- **THEN** las tres responden 410 `INVITACION_NO_VIGENTE` sin ningún dato de la empresa

### Requirement: Hora de vencimiento en los correos
Los correos de invitación, primer acceso y recuperación SHALL decir hasta cuándo sirve el enlace en la hora de Lima, con el día de la semana, el día y el mes escritos.

#### Scenario: Invitación que vence de noche
- **WHEN** una invitación vence el 26 de diciembre a las 23:20 UTC
- **THEN** el correo dice "sábado 26 de diciembre a las 6:20 p. m."

### Requirement: Orden de los roles de una persona
El sistema SHALL guardar el orden en que se dieron los roles a cada persona. El primero es su rol principal. Al cambiar los roles, los que conserva MUST mantener su orden y los nuevos MUST ir al final, en el orden enviado. Al quitar el principal, SHALL pasar a serlo el siguiente. La lista de usuarios MUST mostrar los roles en ese orden. Los permisos MUST seguir siendo la suma de todos los roles.

#### Scenario: Un segundo rol
- **WHEN** a una persona con el rol Cajero se le agrega Almacenero
- **THEN** su rol principal sigue siendo Cajero

#### Scenario: Mismos roles en otro orden
- **WHEN** se guardan los roles Almacenero y Cajero de una persona que ya los tenía como Cajero y Almacenero
- **THEN** su rol principal sigue siendo Cajero

#### Scenario: Se quita el principal
- **WHEN** se le quita Cajero a una persona con Cajero y Almacenero, en ese orden
- **THEN** su rol principal pasa a ser Almacenero

### Requirement: Orden de los roles ya asignados
Para quienes ya tenían varios roles antes de guardar el orden, el sistema SHALL poner primero el rol Administrador y después los demás, del rol más antiguo de la empresa al más nuevo.

#### Scenario: Administrador y cajero
- **WHEN** se actualiza una empresa donde una persona tiene los roles Cajero y Administrador
- **THEN** su rol principal es Administrador y conserva los permisos de los dos
