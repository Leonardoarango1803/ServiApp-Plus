## ADDED Requirements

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
