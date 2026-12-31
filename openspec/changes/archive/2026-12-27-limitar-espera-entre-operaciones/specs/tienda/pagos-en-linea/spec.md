## ADDED Requirements

### Requirement: Resultado de la pasarela siempre guardado
El tiempo máximo de espera entre operaciones MUST NOT cancelar el registro de un reembolso hecho por la pasarela ni de un pago aprobado que llegó por notificación. Ese registro SHALL esperar lo necesario. Las consultas programadas SHALL cortarse al cumplirse la espera y repetirse en la siguiente vuelta.

#### Scenario: Reembolso con el cobro ocupado
- **WHEN** la pasarela devuelve el dinero y el cobro está ocupado por otra operación más de 10 segundos
- **THEN** el reembolso queda registrado al liberarse y la pasarela recibe una sola solicitud

#### Scenario: Pago aprobado con el cobro ocupado
- **WHEN** la pasarela notifica un pago aprobado y el cobro está ocupado más de 10 segundos
- **THEN** el cobro queda aprobado al liberarse

#### Scenario: Consulta programada con el cobro ocupado
- **WHEN** el proceso programado encuentra aprobado un cobro ocupado más de 10 segundos
- **THEN** sigue con los demás y lo aprueba en una vuelta posterior
