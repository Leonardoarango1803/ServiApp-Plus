# tienda/personal (delta)

## MODIFIED Requirements

### Requirement: Vínculo con usuario del sistema
Un empleado SHALL poder vincularse opcionalmente a un usuario del sistema. Al cesarlo, el sistema MUST quitar el acceso de ese usuario a la empresa cuando quien cesa puede gestionarlo. Si aún no aceptó su invitación, ese cese MUST cancelarla y quitarle los roles. Si quitaría el acceso a la última persona administradora activa, SHALL responder 409 `ULTIMO_ADMINISTRADOR` y MUST NOT cambiar nada.

#### Scenario: Cese con usuario vinculado
- **WHEN** una persona administradora cesa a un empleado vinculado a un usuario
- **THEN** el usuario ya no puede iniciar sesión en esa empresa y `accesoPendiente` es falso

#### Scenario: Cese con invitación pendiente
- **WHEN** una persona administradora cesa a un empleado vinculado a una persona que aún no aceptó su invitación
- **THEN** el enlace responde 410 `INVITACION_NO_VIGENTE` y la persona no queda con acceso ni con roles en la empresa

#### Scenario: Cese de la única persona administradora
- **WHEN** la única persona administradora activa cesa al empleado vinculado a su propio usuario
- **THEN** el sistema responde 409 `ULTIMO_ADMINISTRADOR`, el empleado sigue activo con su programación y el usuario conserva su acceso

#### Scenario: Auditoría del acceso quitado
- **WHEN** el cese le quita el acceso a un usuario
- **THEN** la auditoría registra `USUARIOS.USUARIO_DESACTIVADO` con quien lo hizo

## ADDED Requirements

### Requirement: Permiso para vincular un usuario
Agregar, cambiar o quitar el usuario vinculado a un empleado SHALL exigir CONFIGURACION:USUARIOS además de PERSONAL:EDITAR. Sin ese permiso MUST responder 403 y no guardar ningún dato. Guardar al empleado con el mismo vínculo MUST NOT exigirlo.

#### Scenario: Vincular sin permiso
- **WHEN** una persona con PERSONAL:EDITAR y sin CONFIGURACION:USUARIOS crea o edita un empleado con el usuario de otra persona
- **THEN** el sistema responde 403 y no guarda nada

#### Scenario: Quitar el vínculo sin permiso
- **WHEN** esa persona edita a un empleado vinculado sin enviar su `usuarioId`
- **THEN** el sistema responde 403 y el vínculo no cambia

#### Scenario: Editar sin tocar el vínculo
- **WHEN** esa persona cambia el teléfono de un empleado vinculado y envía el mismo `usuarioId`
- **THEN** el cambio se guarda

### Requirement: Acceso pendiente tras el cese
Puede gestionar el acceso quien tiene CONFIGURACION:USUARIOS y, si el usuario tiene el rol Administrador, es además una persona administradora activa. Cuando quien cesa no puede, el cese SHALL guardarse y el acceso MUST NOT cambiar. El cese y la ficha SHALL indicar `accesoPendiente` en verdadero mientras el usuario de un empleado cesado siga activo o invitado, salvo que esté vinculado a otro empleado activo.

#### Scenario: Cese sin permiso para gestionar usuarios
- **WHEN** una persona con PERSONAL:EDITAR y sin CONFIGURACION:USUARIOS cesa a un empleado vinculado a un cajero
- **THEN** el empleado queda CESADO, el cajero conserva su acceso y `accesoPendiente` es verdadero

#### Scenario: Cese de una administradora por quien no lo es
- **WHEN** una persona con PERSONAL:EDITAR y CONFIGURACION:USUARIOS que no es administradora cesa al empleado vinculado a una administradora
- **THEN** el empleado queda CESADO, la administradora conserva su acceso y `accesoPendiente` es verdadero

#### Scenario: Invitación pendiente sin permiso
- **WHEN** una persona sin CONFIGURACION:USUARIOS cesa a un empleado vinculado a alguien que aún no aceptó su invitación
- **THEN** el empleado queda CESADO, la invitación sigue vigente y `accesoPendiente` es verdadero

#### Scenario: Completar el acceso pendiente
- **WHEN** una persona administradora desactiva desde Usuarios al usuario de un empleado cesado con `accesoPendiente` verdadero
- **THEN** al consultar al empleado, `accesoPendiente` es falso
