## ADDED Requirements

### Requirement: Resultado de la pasarela siempre guardado
El tiempo máximo de espera entre operaciones MUST NOT cancelar el registro de lo que la pasarela ya hizo o informó. Ese registro SHALL esperar lo necesario.

#### Scenario: Reembolso con el cobro ocupado
- **WHEN** la pasarela devuelve el dinero y el cobro está ocupado por otra operación más de 10 segundos
- **THEN** el reembolso queda registrado al liberarse y la pasarela recibe una sola solicitud

#### Scenario: Pago aprobado con el cobro ocupado
- **WHEN** la pasarela informa un pago aprobado y el cobro está ocupado más de 10 segundos
- **THEN** el cobro queda aprobado al liberarse
