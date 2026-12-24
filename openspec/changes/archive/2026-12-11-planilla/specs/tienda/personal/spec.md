# tienda/personal (delta)

## ADDED Requirements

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

## MODIFIED Requirements

### Requirement: Adelantos pendientes al cesar
Al cesar a un empleado, el sistema SHALL completar el cese. Si tiene cargos pendientes (adelantos y consumos), la respuesta MUST informar el total pendiente de descontar. Si el módulo PLANILLA tiene acceso efectivo, la respuesta MUST indicar además que falta generar su liquidación.

Los cargos MUST conservarse pendientes hasta que la liquidación los descuente o los condone.

#### Scenario: Cese con adelanto pendiente
- **WHEN** se cesa a Ángel con 50.00 de adelantos pendientes
- **THEN** el empleado queda CESADO y la respuesta informa cargos pendientes por 50.00 y la liquidación pendiente
