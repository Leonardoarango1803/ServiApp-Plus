## MODIFIED Requirements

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

## ADDED Requirements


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
Los intentos fallidos con la clave de una cuenta existente MUST contar para el mismo bloqueo temporal en el inicio de sesión y en el registro público de una empresa, y una cuenta bloqueada MUST rechazarse en ambos. El contador MUST actualizarse sin perder intentos hechos en paralelo.

#### Scenario: Registro con la clave equivocada de una cuenta existente
- **WHEN** alguien envía `POST /api/v1/registro` cinco veces con el correo de una cuenta existente y claves incorrectas, con el límite configurado en 5
- **THEN** la cuenta queda bloqueada y un sexto intento, de registro o de inicio de sesión, responde 423 `CUENTA_BLOQUEADA` aunque la clave sea correcta, sin crear la empresa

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
