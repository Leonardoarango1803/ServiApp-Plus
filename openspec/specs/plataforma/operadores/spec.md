# plataforma/operadores Specification

## Purpose

Define quiénes operan la plataforma y qué puede hacer cada uno, para repartir el trabajo entre administración, soporte y ventas sin compartir una sola cuenta con todos los permisos.

## Requirements

### Requirement: Cuentas de operador
Un operador ADMIN SHALL poder crear cuentas de operador con correo, nombre, rol (`ADMIN`, `SOPORTE` o `VENTAS`) y clave inicial, listarlas, cambiar su rol y desactivarlas o reactivarlas. Desactivar un operador SHALL revocar sus sesiones. La plataforma MUST conservar al menos un ADMIN activo. Un correo que ya es usuario de alguna empresa SHALL poder ser también operador si cumple las reglas de promoción de cuentas existentes.

#### Scenario: Crear un operador de soporte
- **WHEN** un ADMIN crea el operador "Luis" con rol SOPORTE
- **THEN** Luis puede iniciar sesión y su token lo identifica como operador de soporte

#### Scenario: Desactivar al último administrador
- **WHEN** el único ADMIN activo intenta cambiar su rol a VENTAS
- **THEN** el sistema responde 409 indicando que debe quedar al menos un administrador

#### Scenario: Operador desactivado
- **WHEN** un ADMIN desactiva a un operador con sesión abierta
- **THEN** sus sesiones se revocan y, si vuelve a iniciar sesión, su token ya no le da acceso a la API de plataforma

#### Scenario: Operador inicial
- **WHEN** la aplicación arranca con la cuenta de operador configurada por variables de entorno
- **THEN** esa cuenta existe como operador ADMIN

### Requirement: Permisos por rol de operador
Cada ruta de la API de plataforma SHALL exigir uno de los roles de operador y responder 403 a los demás. `ADMIN` SHALL poder todo, incluidos planes y módulos, parámetros globales, cronograma tributario, operadores, migraciones, anulación de pagos y eliminación de notas ajenas.

#### Scenario: Ventas no edita planes
- **WHEN** un operador VENTAS intenta cambiar el precio de un plan
- **THEN** el sistema responde 403

### Requirement: Alcance del rol VENTAS
El rol `VENTAS` SHALL poder listar y ver empresas, registrarlas, asignarles plan, registrar pagos, extender pruebas, suspender y reactivar, registrar notas, gestionar la implementación, asignar su responsable y configurar la marca de la empresa.

#### Scenario: Ventas suspende una empresa
- **WHEN** un operador VENTAS suspende una empresa ACTIVA con motivo
- **THEN** la empresa queda SUSPENDIDA

#### Scenario: Ventas configura la marca
- **WHEN** un operador VENTAS sube el logo de una empresa con plan pagado
- **THEN** el logo queda guardado

### Requirement: Alcance del rol SOPORTE
El rol `SOPORTE` SHALL poder listar y ver empresas con su historial, registrar notas, gestionar la implementación, abrir accesos de soporte, reintentar aprovisionamientos, ver inconsistencias de módulos, recalcular saldos, ver respaldos, restauraciones y respaldos fallidos, y pedir respaldos manuales. Restaurar respaldos, eliminarlos, dar de baja empresas y revertir bajas MUST quedar reservados al rol `ADMIN`.

#### Scenario: Soporte no registra pagos
- **WHEN** un operador SOPORTE intenta registrar un pago
- **THEN** el sistema responde 403

#### Scenario: Ventas registra un pago
- **WHEN** un operador VENTAS registra el pago de una empresa
- **THEN** el pago queda registrado con ese operador como autor

#### Scenario: Soporte pide un respaldo manual
- **WHEN** un operador SOPORTE pide un respaldo manual de una empresa con motivo
- **THEN** el sistema responde 202 con el respaldo EN_CURSO

#### Scenario: Soporte no restaura ni da de baja
- **WHEN** un operador SOPORTE intenta restaurar un respaldo o dar de baja una empresa
- **THEN** el sistema responde 403

### Requirement: Promoción de una cuenta existente a operador
Crear un operador con el correo de una cuenta que ya existe SHALL promover esa cuenta solo si su correo está verificado. Al promoverla, el sistema MUST cerrar todas sus sesiones, conservar su clave e ignorar la clave inicial enviada. Si el correo no está verificado, MUST responder 409 `CORREO_NO_VERIFICADO` sin cambiar la cuenta.

#### Scenario: Promover una cuenta verificada
- **WHEN** un ADMIN crea un operador SOPORTE con el correo de una usuaria de una empresa que aceptó su invitación y tiene una sesión abierta
- **THEN** la cuenta queda como operador SOPORTE, su sesión abierta se revoca y entra con su propia clave, no con la clave inicial enviada

#### Scenario: Promover una cuenta sin verificar
- **WHEN** un ADMIN crea un operador con el correo de una cuenta que se creó en el registro público y nunca verificó su correo
- **THEN** el sistema responde 409 `CORREO_NO_VERIFICADO` y la cuenta no recibe ningún rol de operador

### Requirement: Operador inicial sobre una cuenta existente
Si el correo del operador inicial configurado por variables de entorno ya pertenece a una cuenta sin verificar que no es operador, la aplicación SHALL dejarla, al arrancar, con la clave configurada, el correo verificado y sus sesiones anteriores cerradas.

#### Scenario: Operador inicial con una cuenta sin verificar
- **WHEN** la aplicación arranca con un correo de operador configurado que ya pertenece a una cuenta sin verificar que no es operador
- **THEN** esa cuenta queda como operador ADMIN con la clave configurada, su correo verificado y sus sesiones anteriores cerradas

### Requirement: Vigencia de la autoridad de operador
Cada solicitud a la API de plataforma SHALL comprobar que la cuenta del token siga activa, siga siendo operador y tenga el mismo rol que dice el token. Si alguna de esas condiciones ya no se cumple, el sistema MUST responder 401, aunque el token no haya vencido. El cambio MUST notarse en la siguiente solicitud una vez confirmado.

#### Scenario: Operador desactivado con el token vigente
- **WHEN** un ADMIN desactiva a un operador SOPORTE y ese operador usa su token de acceso, emitido hace 2 minutos, para listar empresas
- **THEN** el sistema responde 401

#### Scenario: Administrador degradado
- **WHEN** un ADMIN cambia a VENTAS el rol de otro ADMIN y este intenta restaurar un respaldo con su token anterior
- **THEN** el sistema responde 401 y no restaura nada

#### Scenario: Operador reactivado
- **WHEN** un operador desactivado es reactivado e inicia sesión de nuevo
- **THEN** su nuevo token vuelve a dar acceso a la API de plataforma según su rol
