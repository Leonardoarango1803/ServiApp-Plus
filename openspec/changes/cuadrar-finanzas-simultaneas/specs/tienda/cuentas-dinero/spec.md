## ADDED Requirements

### Requirement: Operaciones simultáneas sobre una cuenta
El saldo de una cuenta MUST incluir todos sus movimientos, aunque varias operaciones lleguen a la vez. Confirmar un abono de tarjeta o anular un movimiento manual MUST aplicarse una sola vez: si coinciden dos peticiones, la segunda SHALL responder 409 sin mover dinero.

#### Scenario: Dos cobros a la vez en la misma cuenta
- **WHEN** en una cuenta con 1000.00 entran a la vez dos cobros por Yape, de 40.00 y de 30.00
- **THEN** los dos quedan registrados y el saldo es 1070.00

#### Scenario: Dos confirmaciones del mismo abono
- **WHEN** dos personas confirman a la vez el abono de 96.00 de una venta con tarjeta de 100.00
- **THEN** la cuenta del banco recibe 96.00 una sola vez y la segunda petición responde 409

#### Scenario: Venta con tarjeta durante la confirmación
- **WHEN** entra una venta de 50.00 con tarjeta justo antes de confirmar el grupo de ese día, que tenía 100.00
- **THEN** la confirmación cuenta 150.00 vendidos

#### Scenario: Dos anulaciones del mismo movimiento
- **WHEN** dos personas anulan a la vez un egreso manual de 100.00
- **THEN** los 100.00 vuelven a la cuenta una sola vez y la segunda petición responde 409
