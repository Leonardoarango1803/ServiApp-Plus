# tienda/personal (delta)

## ADDED Requirements

### Requirement: Empleados de otra sede
Consultar por identificador un empleado, sus condiciones de pago, sus cargos, sus adelantos o su horario MUST responder 404 si el empleado es de una sede sin acceso para el usuario. Editarlo, cesarlo, cambiar sus condiciones de pago, programarle horarios o quitárselos MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Cambiar de sede a un empleado SHALL exigir acceso a la sede actual y a la nueva, también si otra persona lo muda a la vez. Editarlo sin indicar `sedeId`, o con la misma, SHALL dejarlo en su sede. Al personal de una sede inactiva solo llega quien tiene acceso a todas las sedes, que MUST poder editarlo, cesarlo, registrar su asistencia, liquidarlo y pagarle; es una excepción a la regla general de `plataforma/acceso-sedes`, que en una sede inactiva solo permite consultar.

#### Scenario: Ficha de un empleado de otra sede
- **WHEN** un usuario con acceso solo a "NORTE" consulta por identificador a un empleado de "CENTRO"
- **THEN** el sistema responde 404

#### Scenario: Sueldo de un empleado de otra sede
- **WHEN** ese usuario consulta las condiciones de pago del empleado de "CENTRO"
- **THEN** el sistema responde 404

#### Scenario: Cese en otra sede
- **WHEN** ese usuario cesa al empleado de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, y el empleado sigue activo con su horario y su acceso

#### Scenario: Traer a un empleado de otra sede
- **WHEN** ese usuario edita al empleado de "CENTRO" para pasarlo a "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el empleado sigue en "CENTRO"

#### Scenario: Mudanza simultánea
- **WHEN** un usuario con acceso solo a "NORTE" edita a un empleado de "NORTE" mientras otra persona lo pasa a "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el empleado queda en "CENTRO"

#### Scenario: Edición sin sede
- **WHEN** un usuario cuya sede por defecto es "CENTRO" cambia el teléfono de un empleado de "NORTE" sin enviar `sedeId`
- **THEN** el empleado sigue en "NORTE"

#### Scenario: Cese en una sede cerrada
- **WHEN** "NORTE" está inactiva y se cesa a un empleado de ella
- **THEN** lo cesa un usuario con acceso a todas las sedes, y uno que solo tenía "NORTE" y "CENTRO" recibe 403 `SEDE_NO_PERMITIDA`

### Requirement: Empleado repetido en otra sede
Si el documento o el usuario indicado ya pertenece a un empleado de una sede sin acceso para el usuario, el error MUST NOT incluir el nombre ni el identificador de ese empleado.

#### Scenario: Documento registrado en otra sede
- **WHEN** un usuario con acceso solo a "NORTE" registra un empleado con el DNI de uno de "CENTRO"
- **THEN** el sistema responde 409 y dice que ya existe en otra sede, sin `empleadoId`

### Requirement: Puestos y turnos de toda la empresa
Crear o editar un puesto, cambiar su sueldo base o crear un turno SHALL exigir acceso a todas las sedes, además del permiso del módulo. Sin él, MUST responder 403 `SEDE_NO_PERMITIDA`. Consultarlos y usarlos no cambia.

#### Scenario: Sueldo base desde una sola sede
- **WHEN** un usuario con `PERSONAL:EDITAR` y acceso solo a "NORTE" cambia el sueldo base de un puesto
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el monto no cambia
