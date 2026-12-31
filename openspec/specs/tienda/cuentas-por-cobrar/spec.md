# tienda/cuentas-por-cobrar Specification

## Purpose

Lleva lo que los clientes deben por ventas a cuenta: documentos por cobrar con vencimiento, cobros parciales o totales, estado de cuenta y antigüedad de la deuda, para que la tienda sepa quién le debe y desde cuándo.

## Requirements

### Requirement: Documento por cobrar por venta a cuenta
Cada venta confirmada con pago "a cuenta" SHALL generar un documento por cobrar del cliente con el monto a cuenta, saldo pendiente igual a ese monto, fecha de emisión y fecha de vencimiento igual a la emisión más PLAZO_CREDITO_DIAS. El saldo del cliente MUST ser la suma de los saldos pendientes de sus documentos.

#### Scenario: Venta parcialmente a cuenta
- **WHEN** PLAZO_CREDITO_DIAS es 30 y el 2026-03-01 se vende por 120.00 a un cliente pagando 20.00 en efectivo y 100.00 a cuenta
- **THEN** se genera un documento por cobrar de 100.00 con saldo 100.00 y vencimiento 2026-03-31, y el saldo del cliente aumenta en 100.00

#### Scenario: Venta sin pago a cuenta
- **WHEN** se registra una venta pagada íntegramente en efectivo
- **THEN** no se genera ningún documento por cobrar

### Requirement: Registro de cobros
Un usuario con VENTAS:COBRAR SHALL registrar cobros a un cliente con monto positivo, medio de pago activo distinto de "a cuenta", fecha y nota opcional. El cobro MUST aplicarse a los documentos indicados o, si no se indican, a los pendientes del más antiguo al más reciente, y MUST rechazarse si supera la deuda pendiente.

#### Scenario: Cobro parcial a los más antiguos
- **WHEN** un cliente tiene documentos pendientes de 100.00 del 2026-03-01 y de 50.00 del 2026-03-10 y se le cobran 120.00 en efectivo sin indicar documentos
- **THEN** el documento del 2026-03-01 queda pagado, al del 2026-03-10 le quedan 30.00 y el saldo del cliente pasa a 30.00

#### Scenario: Cobro aplicado a un documento elegido
- **WHEN** se cobran 50.00 por Yape indicando el documento del 2026-03-10
- **THEN** ese documento queda pagado y el del 2026-03-01 conserva su saldo

#### Scenario: Cobro mayor que la deuda
- **WHEN** se intenta cobrar 200.00 a un cliente que debe 150.00
- **THEN** el sistema rechaza el cobro indicando la deuda pendiente de 150.00

#### Scenario: Cobro con medio "a cuenta"
- **WHEN** se intenta registrar un cobro con el medio de pago A_CUENTA
- **THEN** el sistema rechaza el cobro con un error de validación del medio de pago

#### Scenario: Cobro en efectivo con caja
- **WHEN** un cajero con sesión de caja abierta registra un cobro de 40.00 en efectivo
- **THEN** su sesión registra un ingreso de efectivo de 40.00 con referencia al cobro

### Requirement: Anulación de cobros
Un usuario con VENTAS:ANULAR SHALL poder anular un cobro con motivo obligatorio. La anulación MUST devolver el saldo a los documentos a los que se aplicó, conservar el cobro marcado como ANULADO y, si fue en efectivo, registrar el egreso en la sesión de caja donde entró, si sigue abierta. Si esa sesión ya cerró, el egreso va a la caja que corresponda a quien anula.

#### Scenario: Anulación de un cobro
- **WHEN** se anula con motivo un cobro de 120.00 aplicado a dos documentos
- **THEN** ambos documentos recuperan los saldos que tenían antes del cobro, el cobro queda ANULADO y el saldo del cliente aumenta en 120.00

#### Scenario: Cobro ya anulado
- **WHEN** se intenta anular un cobro que ya está ANULADO
- **THEN** el sistema rechaza la operación con un error de conflicto

#### Scenario: Cajero sin permiso para anular
- **WHEN** un usuario con VENTAS:COBRAR y sin VENTAS:ANULAR intenta anular un cobro
- **THEN** el sistema responde 403, y el cobro, los documentos y la caja no cambian

#### Scenario: Cobro de la caja de otra persona
- **WHEN** la encargada anula un cobro de 40.00 en efectivo que entró en la sesión abierta de un cajero
- **THEN** el egreso de 40.00 se registra en la sesión del cajero

#### Scenario: Cobro de una caja ya cerrada
- **WHEN** la encargada, con su propia sesión abierta, anula un cobro de 40.00 en efectivo cuya sesión ya cerró
- **THEN** el egreso de 40.00 se registra en la sesión de la encargada y la sesión cerrada no cambia

### Requirement: Límite de crédito
El cliente SHALL poder tener un límite de crédito opcional. Si lo tiene, una venta MUST rechazarse cuando su monto a cuenta más el saldo actual del cliente supere el límite. Sin límite definido, no se aplica control.

#### Scenario: Venta que excede el límite
- **WHEN** un cliente con límite 500.00 y saldo 450.00 intenta una venta con 80.00 a cuenta
- **THEN** el sistema rechaza la venta con el código LIMITE_CREDITO indicando el crédito disponible de 50.00

#### Scenario: Venta dentro del límite
- **WHEN** el mismo cliente intenta una venta con 50.00 a cuenta
- **THEN** la venta se registra y el saldo del cliente queda en 500.00

### Requirement: Estado de cuenta del cliente
Un usuario con VENTAS:CUENTAS SHALL consultar el estado de cuenta de un cliente en un rango de fechas, con saldo inicial, documentos y cobros en orden cronológico (incluidos los anulados, marcados como tales), saldo final y documentos pendientes con sus días de vencidos.

#### Scenario: Estado de cuenta del mes
- **WHEN** se consulta el estado de cuenta de marzo de 2026 de un cliente con dos documentos y un cobro en ese mes
- **THEN** el resultado lista los dos documentos y el cobro en orden de fecha, con un saldo final igual al saldo inicial más los documentos menos los cobros vigentes

### Requirement: Antigüedad de la deuda
El sistema SHALL reportar, a una fecha de corte, el saldo pendiente por cliente agrupado en por vencer, 1–30, 31–60, 61–90 y más de 90 días vencidos, con totales por tramo y total general.

#### Scenario: Deuda vencida
- **WHEN** a la fecha de corte 2026-06-15 un cliente tiene 100.00 vencido el 2026-03-31 y 30.00 que vence el 2026-06-20
- **THEN** el reporte muestra 100.00 en el tramo de 61–90 días y 30.00 en por vencer para ese cliente

### Requirement: Deuda y cobros solo de las sedes del usuario
El saldo y el estado de cuenta de un cliente SHALL contar solo los documentos de las sedes del usuario, también en el saldo inicial, y los cobros por la parte que pagó esos documentos. Un usuario sin acceso a todas las sedes MUST cobrar solo documentos de sus sedes. El límite de crédito MUST seguir comprobándose contra la deuda total del cliente.

#### Scenario: Cliente con deuda en dos tiendas
- **WHEN** un cliente debe S/ 300 en CENTRO y S/ 100 en NORTE, y un usuario de NORTE pide su estado de cuenta
- **THEN** ve una deuda de S/ 100 y ningún movimiento de CENTRO

#### Scenario: Cobro mayor que la deuda de la tienda
- **WHEN** ese usuario registra un cobro de S/ 200 al cliente
- **THEN** el sistema lo rechaza indicando una deuda de S/ 100, y la de CENTRO no cambia

#### Scenario: Límite con deuda en otra tienda
- **WHEN** el cliente tiene un límite de S/ 500 y el usuario de NORTE le vende S/ 150 a cuenta
- **THEN** el sistema rechaza la venta e indica S/ 100 disponibles

### Requirement: Cobros de otra sede
Leer un cobro de otra sede MUST responder 404. Anularlo MUST exigir acceso a la sede del cobro y a las de los documentos que pagó; sin él MUST responder 403 `SEDE_NO_PERMITIDA` sin devolver dinero. Repetir una `Idempotency-Key` usada en un cobro de otra sede MUST responder 403 y MUST NOT mostrarlo.

#### Scenario: Anular un cobro de otra tienda
- **WHEN** un usuario de NORTE anula un cobro de CENTRO
- **THEN** recibe 403, el cobro sigue vigente y la deuda del cliente no cambia

### Requirement: Saldo del cliente con operaciones a la vez
El saldo de un cliente SHALL conservar todos los cobros, ventas a cuenta, devoluciones y anulaciones, aunque coincidan entre sí o con la edición de sus datos. Editar los datos de un cliente MUST NOT cambiar su saldo.

#### Scenario: Editar el teléfono durante un cobro
- **WHEN** un cliente debe 100.00 y se cambia su teléfono mientras otra persona le registra un cobro de 50.00
- **THEN** el cliente queda con el teléfono nuevo y un saldo de 50.00
