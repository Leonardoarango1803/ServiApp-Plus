## ADDED Requirements

### Requirement: Saldo del cliente con operaciones a la vez
El saldo de un cliente SHALL conservar todos los cobros, ventas a cuenta, devoluciones y anulaciones, aunque coincidan entre sí o con la edición de sus datos. Editar los datos de un cliente MUST NOT cambiar su saldo.

#### Scenario: Editar el teléfono durante un cobro
- **WHEN** un cliente debe 100.00 y se cambia su teléfono mientras otra persona le registra un cobro de 50.00
- **THEN** el cliente queda con el teléfono nuevo y un saldo de 50.00
