# Delta: plataforma/operadores

## MODIFIED Requirements

### Requirement: Cuentas de operador
Un operador ADMIN SHALL poder crear cuentas de operador con correo, nombre y rol (`ADMIN`, `SOPORTE` o `VENTAS`), listarlas, cambiar su rol y desactivarlas o reactivarlas. Una cuenta nueva SHALL recibir su primer acceso por correo o en pantalla. Desactivar un operador SHALL revocar sus sesiones. La plataforma MUST conservar al menos un ADMIN activo. Un correo que ya es usuario de alguna empresa SHALL poder ser también operador si cumple las reglas de promoción.

#### Scenario: Crear un operador de soporte
- **WHEN** un ADMIN crea el operador "Luis" con rol SOPORTE y Luis crea su contraseña con el acceso que recibe
- **THEN** Luis entra y su token lo identifica como operador de soporte

#### Scenario: Desactivar al último administrador
- **WHEN** el único ADMIN activo intenta cambiar su rol a VENTAS
- **THEN** el sistema responde 409 indicando que debe quedar al menos un administrador

#### Scenario: Operador desactivado
- **WHEN** un ADMIN desactiva a un operador con sesión abierta
- **THEN** sus sesiones se revocan y, si vuelve a iniciar sesión, su token ya no le da acceso a la API de plataforma

#### Scenario: Operador inicial
- **WHEN** la aplicación arranca con la cuenta de operador configurada por variables de entorno
- **THEN** esa cuenta existe como operador ADMIN y entra con la clave configurada, sin clave temporal

### Requirement: Promoción de una cuenta existente a operador
Crear un operador con el correo de una cuenta que ya existe SHALL promover esa cuenta solo si su correo está verificado. Al promoverla, el sistema MUST cerrar todas sus sesiones y conservar su clave, sin emitir un acceso nuevo. Si el correo no está verificado, MUST responder 409 `CORREO_NO_VERIFICADO` sin cambiar la cuenta.

#### Scenario: Promover una cuenta verificada
- **WHEN** un ADMIN crea un operador SOPORTE con el correo de una usuaria de una empresa que aceptó su invitación y tiene una sesión abierta
- **THEN** la cuenta queda como operador SOPORTE, su sesión abierta se revoca y entra con su propia clave

#### Scenario: Promover una cuenta sin verificar
- **WHEN** un ADMIN crea un operador con el correo de una cuenta que se creó en el registro público y nunca verificó su correo
- **THEN** el sistema responde 409 `CORREO_NO_VERIFICADO` y la cuenta no recibe ningún rol de operador

## ADDED Requirements

### Requirement: Primer acceso de un operador
La lista de operadores SHALL indicar si cada uno ya creó su contraseña. Un operador ADMIN SHALL poder generar otro acceso, por correo o en pantalla, para un operador activo que no la haya creado. Si ya la creó, MUST responder 409 `CLAVE_YA_CREADA`. Una cuenta existente promovida a operador MUST NOT recibir un acceso nuevo.

#### Scenario: Clave vencida de un operador
- **WHEN** la clave temporal de un operador venció y un ADMIN genera otra en pantalla
- **THEN** el operador crea su contraseña con la clave nueva y la vencida ya no sirve

#### Scenario: Operador con contraseña propia
- **WHEN** un ADMIN intenta generar un acceso para un operador que ya creó su contraseña
- **THEN** el sistema responde 409 `CLAVE_YA_CREADA` y su contraseña no cambia

#### Scenario: Ventas no genera accesos de operadores
- **WHEN** un operador VENTAS intenta generar un acceso para otro operador
- **THEN** el sistema responde 403
