# Spec Delta

## ADDED Requirements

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
Al cesar a un empleado con adelantos pendientes, el sistema SHALL completar el cese e informar en la respuesta el total pendiente de descontar. Los adelantos MUST conservarse pendientes para su liquidación.

#### Scenario: Cese con adelanto pendiente
- **WHEN** se cesa a Ángel con 50.00 de adelantos pendientes
- **THEN** el empleado queda CESADO y la respuesta informa adelantos pendientes por 50.00
