# tienda/personal (delta)

## MODIFIED Requirements

### Requirement: Vínculo con usuario del sistema
Un empleado SHALL poder vincularse opcionalmente a un usuario del sistema; al cesar al empleado el sistema MUST desactivar el acceso de ese usuario a la empresa. Si aún no aceptó su invitación, el cese MUST cancelarla y quitarle los roles. Si ese usuario es la última persona administradora activa, el cese SHALL responder 409 `ULTIMO_ADMINISTRADOR` y MUST NOT cambiar nada.

#### Scenario: Cese con usuario vinculado
- **WHEN** se cesa a un empleado vinculado a un usuario
- **THEN** el usuario ya no puede iniciar sesión en esa empresa

#### Scenario: Cese con invitación pendiente
- **WHEN** se cesa a un empleado vinculado a una persona que aún no aceptó su invitación
- **THEN** el enlace responde 410 `INVITACION_NO_VIGENTE` y la persona no queda con acceso ni con roles en la empresa

#### Scenario: Cese de la única persona administradora
- **WHEN** se cesa al empleado vinculado a la única persona administradora activa de la empresa
- **THEN** el sistema responde 409 `ULTIMO_ADMINISTRADOR`, el empleado sigue activo con su programación y el usuario conserva su acceso
