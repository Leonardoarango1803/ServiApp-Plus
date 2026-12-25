# tienda/personal (delta)

## MODIFIED Requirements

### Requirement: Vínculo con usuario del sistema
Un empleado SHALL poder vincularse opcionalmente a un usuario del sistema. Agregar, cambiar o quitar ese vínculo MUST exigir CONFIGURACION:USUARIOS además de PERSONAL:EDITAR; sin ese permiso SHALL responder 403 sin que nada cambie. Al cesar al empleado, el sistema MUST quitar el acceso de ese usuario a la empresa cuando quien cesa puede gestionarlo, y MUST NOT dejarla sin una persona administradora activa.

#### Scenario: Cese con usuario vinculado
- **WHEN** una persona administradora cesa a un empleado vinculado a un usuario
- **THEN** el usuario ya no puede iniciar sesión en esa empresa y `accesoPendiente` es falso

#### Scenario: Cese de la única persona administradora
- **WHEN** la única persona administradora activa de la empresa cesa al empleado vinculado a su propio usuario
- **THEN** el sistema responde 409 `ULTIMO_ADMINISTRADOR`, el empleado sigue activo con su programación y el usuario conserva su acceso

#### Scenario: Cese con invitación pendiente
- **WHEN** una persona administradora cesa a un empleado vinculado a un usuario que todavía no aceptó su invitación
- **THEN** la invitación queda cancelada y ya no se puede aceptar

#### Scenario: Vincular sin permiso
- **WHEN** una persona con PERSONAL:EDITAR y sin CONFIGURACION:USUARIOS crea o edita un empleado con el usuario de otra persona
- **THEN** el sistema responde 403 y el vínculo no cambia

#### Scenario: Quitar el vínculo sin permiso
- **WHEN** esa persona edita a un empleado vinculado sin enviar su `usuarioId`
- **THEN** el sistema responde 403 y el vínculo no cambia

#### Scenario: Editar sin tocar el vínculo
- **WHEN** esa persona cambia el teléfono de un empleado vinculado y envía el mismo `usuarioId`
- **THEN** el cambio se guarda

## ADDED Requirements

### Requirement: Acceso pendiente tras el cese
Puede gestionar el acceso quien tiene CONFIGURACION:USUARIOS y, si el usuario tiene el rol Administrador, es además una persona administradora activa. Cuando quien cesa no puede, el cese SHALL guardarse y el acceso MUST NOT cambiar. El cese y la consulta del empleado SHALL indicar `accesoPendiente` en verdadero mientras ese usuario siga activo o invitado.

#### Scenario: Cese sin permiso para gestionar usuarios
- **WHEN** una persona con PERSONAL:EDITAR y sin CONFIGURACION:USUARIOS cesa a un empleado vinculado a un cajero
- **THEN** el empleado queda CESADO, el cajero conserva su acceso y `accesoPendiente` es verdadero

#### Scenario: Cese de una administradora por quien no lo es
- **WHEN** una persona con PERSONAL:EDITAR y CONFIGURACION:USUARIOS que no es administradora cesa al empleado vinculado a una administradora
- **THEN** el empleado queda CESADO, la administradora conserva su acceso y `accesoPendiente` es verdadero

#### Scenario: Completar el acceso pendiente
- **WHEN** una persona administradora desactiva desde Usuarios al usuario de un empleado cesado con `accesoPendiente` verdadero
- **THEN** al consultar al empleado, `accesoPendiente` es falso
