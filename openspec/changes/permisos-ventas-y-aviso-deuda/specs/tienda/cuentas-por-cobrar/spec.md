## MODIFIED Requirements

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
