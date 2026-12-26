## ADDED Requirements

### Requirement: Operaciones simultáneas sobre alquileres
Lo cobrado o pagado de una cuota y de sus cargos MUST conservarse aunque a la vez otra operación cambie, consulte o repita un cobro del mismo contrato. La operación que llega segunda SHALL esperar a la primera y partir de lo que dejó.

#### Scenario: Agregar un cargo mientras se cobra
- **WHEN** se cobra completa una cuota con renta de 300.00 y a la vez otra persona le agrega un cargo de 20.00
- **THEN** la renta sigue pagada y solo quedan pendientes los 20.00 del cargo

#### Scenario: Quitar un cargo mientras se cobra
- **WHEN** se cobra una cuota con un cargo de 20.00 y a la vez otra persona quita ese cargo
- **THEN** quitar el cargo responde 409, porque ya tiene pagos aplicados

#### Scenario: Repetir un cobro mientras entra otro
- **WHEN** se repite un cobro con la misma Idempotency-Key mientras se registra otro del mismo contrato
- **THEN** el cobro repetido no se registra otra vez y el nuevo conserva lo que pagó
