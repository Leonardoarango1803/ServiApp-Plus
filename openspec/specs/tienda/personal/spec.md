# tienda/personal Specification

## Purpose
Registra a los trabajadores de la empresa, sus puestos con la remuneración base que usará la futura planilla, y los horarios y turnos que cumplen en cada sede.

## Requirements

### Requirement: Gestión de empleados
El sistema SHALL permitir crear, editar y dar de baja empleados con tipo y número de documento único por empresa, nombres, apellidos, teléfono, fecha de ingreso, puesto, sede y estado (ACTIVO, CESADO). Dar de baja MUST registrar fecha y motivo de cese y conservar el historial.

#### Scenario: Alta de empleado
- **WHEN** se registra un empleado con DNI 40123456, puesto "Cajero" y sede principal
- **THEN** el empleado queda ACTIVO en la empresa

#### Scenario: Cese
- **WHEN** se cesa a un empleado con fecha y motivo
- **THEN** el empleado queda CESADO, deja de aparecer en la programación de horarios y su historial se conserva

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

### Requirement: Puestos
El sistema SHALL permitir definir puestos con nombre, descripción, tipo de remuneración (mensual, quincenal, semanal, diaria o por hora) y monto base. Cambiar el monto base MUST conservar el historial con fecha de vigencia.

#### Scenario: Cambio de remuneración
- **WHEN** el puesto "Cajero" cambia de 1130.00 a 1200.00 mensuales desde el 1 de enero
- **THEN** el historial del puesto muestra ambos montos con sus fechas de vigencia

### Requirement: Turnos
El sistema SHALL permitir definir turnos con nombre, hora de inicio, hora de fin y descanso, admitiendo turnos que cruzan la medianoche.

#### Scenario: Turno nocturno
- **WHEN** se define el turno "Noche" de 22:00 a 06:00
- **THEN** el turno se guarda con duración de 8 horas

### Requirement: Horarios del personal
El sistema SHALL asignar turnos a empleados por fecha o con un patrón semanal y MUST impedir asignar a un mismo empleado turnos que se superpongan.

#### Scenario: Patrón semanal
- **WHEN** se asigna a un empleado el turno "Mañana" de lunes a sábado por el mes de enero
- **THEN** el horario del empleado muestra ese turno en cada lunes a sábado del mes

#### Scenario: Superposición
- **WHEN** se asigna a un empleado un turno de 14:00 a 22:00 el mismo día que ya tiene uno de 08:00 a 16:00
- **THEN** el sistema rechaza la asignación indicando el turno en conflicto

### Requirement: Consulta de horarios
El sistema SHALL mostrar el horario por empleado y por sede para un rango de fechas, con las horas programadas totales por empleado.

#### Scenario: Horario semanal de sede
- **WHEN** se consulta el horario de la sede principal para una semana
- **THEN** el sistema devuelve por día los empleados programados y sus turnos, y las horas totales por empleado

### Requirement: Adelantos al personal
Cada egreso de caja con naturaleza ADELANTO_PERSONAL SHALL generar un adelanto del empleado indicado, con fecha, monto, saldo por descontar igual al monto y referencia al movimiento de caja. El empleado MUST estar ACTIVO. Un usuario con PERSONAL:VER MUST poder consultar los adelantos de un empleado y su total pendiente.

#### Scenario: Adelanto registrado desde la caja
- **WHEN** se registra en la caja un adelanto de 50.00 al empleado Ángel
- **THEN** Ángel tiene un adelanto de 50.00 con saldo por descontar 50.00 y referencia al movimiento de caja

#### Scenario: Adelanto a un empleado cesado
- **WHEN** se intenta registrar un adelanto a un empleado CESADO
- **THEN** el sistema rechaza el egreso indicando que el empleado está cesado

#### Scenario: Total pendiente
- **WHEN** Ángel recibió adelantos de 50.00 y 30.00 sin descontar
- **THEN** la consulta muestra los dos adelantos y un total pendiente de 80.00

### Requirement: Adelantos pendientes al cesar
Al cesar a un empleado, el sistema SHALL completar el cese. Si tiene cargos pendientes (adelantos y consumos), la respuesta MUST informar el total pendiente de descontar. Si el módulo PLANILLA tiene acceso efectivo, la respuesta MUST indicar además que falta generar su liquidación.

Los cargos MUST conservarse pendientes hasta que la liquidación los descuente o los condone.

#### Scenario: Cese con adelanto pendiente
- **WHEN** se cesa a Ángel con 50.00 de adelantos pendientes
- **THEN** el empleado queda CESADO y la respuesta informa cargos pendientes por 50.00 y la liquidación pendiente

### Requirement: Régimen laboral y sistema de pensión
Cada empleado SHALL registrar:
- régimen laboral: SIN_PLANILLA (por defecto), MYPE_MICRO, MYPE_PEQUENA o GENERAL;
- sistema de pensión: NINGUNO (por defecto), ONP o AFP.

AFP MUST indicar la administradora (INTEGRA, PRIMA, PROFUTURO o HABITAT) y MAY indicar el CUSPP. Estos datos aparecen en la boleta interna pero todavía no generan aportes ni beneficios.

#### Scenario: Valores por defecto
- **WHEN** se registra un empleado sin indicar régimen ni pensión
- **THEN** el empleado queda con régimen SIN_PLANILLA y sistema de pensión NINGUNO

#### Scenario: AFP sin administradora
- **WHEN** se indica sistema de pensión AFP sin administradora
- **THEN** el sistema rechaza la edición con un error de validación

### Requirement: Condiciones de pago del empleado
Cada empleado SHALL tener estas condiciones de pago:
- tipo: PERMANENTE o EVENTUAL, este con fecha de fin prevista opcional;
- modalidad: POR_DIA, con tarifas de día completo, de medio día y de hora extra, o SUELDO_FIJO, con monto y tarifa de hora extra;
- frecuencia: DIARIA, SEMANAL (con su día de pago), QUINCENAL, MENSUAL o AL_TERMINO;
- inicio de pagos, por defecto la fecha de ingreso.

SUELDO_FIJO MUST usar una frecuencia SEMANAL, QUINCENAL o MENSUAL.

#### Scenario: Tarifas propias de una vendedora
- **WHEN** a Brígida se le asigna POR_DIA con 40.00 por día completo, 20.00 por medio día y 6.00 por hora extra, cobrando los martes
- **THEN** sus condiciones quedan registradas con frecuencia SEMANAL y día de pago martes

#### Scenario: Personal de apoyo
- **WHEN** se registra a un empleado EVENTUAL con fin previsto en 5 días, POR_DIA a 35.00 y frecuencia AL_TERMINO
- **THEN** el empleado queda activo y se le pagará con su liquidación

#### Scenario: Sueldo fijo diario
- **WHEN** se indica SUELDO_FIJO con frecuencia DIARIA
- **THEN** el sistema rechaza las condiciones con un error de validación

### Requirement: Condiciones por defecto e historial de tarifas
Al crear un empleado sin condiciones de pago, el sistema SHALL proponerlas desde su puesto:
- un puesto DIARIA da POR_DIA, con el monto base como día completo y la mitad como medio día;
- un puesto MENSUAL, QUINCENAL o SEMANAL da SUELDO_FIJO con esa frecuencia;
- un puesto POR_HORA no propone nada y las condiciones MUST indicarse.

Los cambios de tarifa o de sueldo MUST guardarse con fecha de vigencia y conservar los anteriores.

#### Scenario: Aumento desde una fecha
- **WHEN** la tarifa de día completo de Brígida sube de 40.00 a 45.00 desde el lunes 15
- **THEN** los días hasta el domingo 14 se pagan a 40.00 y desde el lunes 15 a 45.00

### Requirement: Jornada del turno
Cada turno SHALL indicar su jornada: COMPLETA (por defecto) o MEDIA. Un empleado MAY tener turnos de distinta jornada en distintos días, fijos o rotativos, y la asistencia usa esa jornada para proponer sus marcas.

#### Scenario: Turno de medio día
- **WHEN** se define el turno "Mañana" de 08:00 a 14:00 con jornada MEDIA
- **THEN** el turno se guarda como de media jornada

### Requirement: Cargos al personal
El sistema SHALL llevar los cargos al personal que se descuentan del pago. Hay dos tipos:
- ADELANTO: se entrega desde la caja;
- CONSUMO: una compra del empleado con descuento por planilla.

Cada cargo tiene empleado, fecha, monto, saldo, descripción y referencia al origen. Un usuario con PERSONAL:VER MUST poder consultar los cargos de un empleado, por tipo y estado, con su total pendiente.

#### Scenario: Cargos de Melany
- **WHEN** Melany tiene un adelanto de 10.00 y un consumo de 35.00 por una prenda, ambos sin descontar
- **THEN** la consulta muestra los dos cargos con su tipo y un total pendiente de 45.00

### Requirement: Descuento y condonación de cargos
La planilla SHALL descontar los cargos total o parcialmente. Cada descuento baja el saldo del cargo y queda registrado con el periodo que lo aplicó. Los estados de un cargo son:
- PENDIENTE: tiene saldo;
- DESCONTADO: el saldo llegó a 0.00;
- CONDONADO: se perdonó el saldo en una liquidación;
- ANULADO: se anuló su origen antes de cualquier descuento.

#### Scenario: Descuento parcial
- **WHEN** un periodo confirmado descuenta 20.00 del adelanto de 50.00 de Ángel
- **THEN** el adelanto sigue PENDIENTE con saldo 30.00 y muestra el descuento de 20.00 con la referencia al periodo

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
