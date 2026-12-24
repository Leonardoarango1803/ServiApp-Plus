## MODIFIED Requirements

### Requirement: Protección contra fuerza bruta
El sistema SHALL bloquear temporalmente una cuenta después de un número configurable de intentos fallidos consecutivos y SHALL limitar la tasa de intentos por dirección IP. En el inicio de sesión, una cuenta bloqueada MUST rechazarse con la misma respuesta 401 genérica que una clave equivocada o un correo sin cuenta, sin comprobar la clave.

#### Scenario: Bloqueo temporal
- **WHEN** una cuenta acumula 5 intentos fallidos consecutivos con el límite configurado en 5
- **THEN** los siguientes intentos se rechazan durante el tiempo de bloqueo configurado, aun con la contraseña correcta

#### Scenario: Cuenta bloqueada indistinguible de un correo sin cuenta
- **WHEN** alguien hace 6 intentos de inicio de sesión con claves equivocadas contra un correo con cuenta y 6 contra un correo sin cuenta, con el límite configurado en 5
- **THEN** los 12 intentos responden 401 con el mismo código y el mismo mensaje "Credenciales inválidas"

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

## ADDED Requirements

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
