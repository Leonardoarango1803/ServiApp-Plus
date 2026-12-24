# Spec Delta

## MODIFIED Requirements

### Requirement: Ventas a cuenta
Un pago "a cuenta" SHALL exigir un cliente identificado, respetar su límite de crédito y generar un documento por cobrar por el monto a cuenta que aumenta el saldo pendiente del cliente.

#### Scenario: Venta a cuenta sin cliente
- **WHEN** se registra un pago a cuenta sin cliente
- **THEN** el sistema rechaza la venta indicando que el cliente es obligatorio

#### Scenario: Venta a cuenta con cliente
- **WHEN** se registra una venta de 80.00 con 80.00 a cuenta para un cliente sin límite de crédito
- **THEN** la venta se confirma, se genera un documento por cobrar de 80.00 y el saldo del cliente aumenta en 80.00

### Requirement: Anulación de ventas
El sistema SHALL permitir anular una venta detallada con motivo y usuario autorizado; la anulación MUST devolver el stock y conservar la venta original marcada como ANULADA. El correlativo MUST NOT reutilizarse. Si la venta tuvo pagos en efectivo, MUST registrar el egreso en la caja. Una venta con cobros vigentes en su documento por cobrar MUST NOT anularse; sin cobros, MUST anular el documento y restar su monto del saldo del cliente.

#### Scenario: Anulación
- **WHEN** un usuario con permiso VENTAS:ANULAR anula una venta de 2 unidades
- **THEN** la venta queda ANULADA, el stock aumenta en 2 y el correlativo sigue reservado

#### Scenario: Anulación con efectivo y caja abierta
- **WHEN** un cajero con sesión abierta anula una venta que tuvo 30.00 en efectivo
- **THEN** la venta queda ANULADA y su sesión registra un egreso de 30.00 con referencia a la anulación

#### Scenario: Anulación de venta a cuenta sin cobros
- **WHEN** se anula una venta con 80.00 a cuenta cuyo documento no tiene cobros
- **THEN** la venta y su documento por cobrar quedan ANULADOS y el saldo del cliente disminuye en 80.00

#### Scenario: Anulación de venta a cuenta con cobros
- **WHEN** se intenta anular una venta cuyo documento por cobrar tiene un cobro vigente de 30.00
- **THEN** el sistema rechaza la anulación con el código VENTA_CON_COBROS indicando los cobros que deben anularse primero
