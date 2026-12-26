## ADDED Requirements

### Requirement: Operaciones simultáneas sobre gastos fijos
Un pago, recibo u omisión de una obligación MUST conservarse aunque a la vez se edite, consulte o desactive su gasto. La operación que llega segunda SHALL esperar a la primera y partir de lo que dejó.

#### Scenario: Editar el gasto mientras se paga
- **WHEN** se paga una obligación de 100.00 y a la vez otra persona cambia el monto del gasto a 120.00
- **THEN** la obligación pagada sigue con 100.00 pagados y no vuelve a aparecer pendiente

#### Scenario: Corregir un recibo mientras se cobra su reparto
- **WHEN** se corrige de 100.00 a 200.00 un recibo que un inquilino paga al 50 % y a la vez se cobra la cuota de ese inquilino
- **THEN** el cargo queda en 100.00 y el cobro se aplica sobre ese monto
