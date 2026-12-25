# plataforma/autenticacion (delta)

## ADDED Requirements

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
