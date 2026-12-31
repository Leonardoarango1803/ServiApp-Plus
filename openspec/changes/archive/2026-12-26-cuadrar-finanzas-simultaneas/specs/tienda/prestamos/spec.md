## ADDED Requirements

### Requirement: Operaciones simultáneas sobre un préstamo
La anulación de un pago MUST aplicarse una sola vez, aunque dos personas la pidan a la vez: la segunda petición SHALL responder 409 sin cambiar la deuda ni devolver el dinero otra vez. Un préstamo consultado mientras se paga SHALL mostrarse con ese pago ya aplicado si la consulta tuvo que esperarlo.

#### Scenario: Dos anulaciones del mismo pago
- **WHEN** dos personas anulan a la vez un pago de 2000.00 de capital de un préstamo de 5000.00, hecho desde una cuenta
- **THEN** se deben 5000.00, la cuenta recupera 2000.00 una sola vez y la segunda petición responde 409

#### Scenario: Consulta durante un pago
- **WHEN** se consulta un préstamo de interés mensual de 5000.00 mientras se registra un pago de 2000.00 de capital
- **THEN** la consulta espera al pago y muestra 3000.00 pendientes
