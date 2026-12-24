# tienda/fondo-guardado (delta)

## ADDED Requirements

### Requirement: Salidas registradas por la planilla
La planilla SHALL registrar salidas del fondo con naturaleza PAGO_PERSONAL, el empleado como responsable y referencia al pago, con el mismo control de saldo (SALDO_INSUFICIENTE). Quien paga solo necesita su permiso de planilla. Al anular el pago, la planilla registra una entrada de reversión al apartado de origen, o al saldo general si el apartado está cerrado. El resumen por naturaleza MUST restar esa entrada de PAGO_PERSONAL.

#### Scenario: Pago de planilla desde el fondo
- **WHEN** la planilla paga 1200.00 a un cajero desde el saldo general, que tiene 2000.00
- **THEN** el fondo registra una salida PAGO_PERSONAL con el cajero como responsable y referencia al pago, y el saldo queda en 800.00

#### Scenario: Anulación de un pago de planilla desde el fondo
- **WHEN** se anula ese pago de 1200.00
- **THEN** el fondo registra una entrada de 1200.00 al saldo general y el resumen por naturaleza ya no cuenta esos 1200.00 como PAGO_PERSONAL
