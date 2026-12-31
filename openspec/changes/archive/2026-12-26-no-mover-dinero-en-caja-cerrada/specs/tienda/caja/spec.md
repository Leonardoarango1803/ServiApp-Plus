## ADDED Requirements

### Requirement: Operaciones que coinciden con el cierre
Si una sesión se cierra mientras otra operación espera para mover dinero en ella, la operación MUST rechazarse con 409 completa, sin dejar movimiento en la sesión ni ningún otro efecto. Vale para todos los módulos que registran en la caja. Si la operación llegó primero, el cierre SHALL esperarla e incluirla en el efectivo esperado.

#### Scenario: Venta que llega durante el cierre
- **WHEN** una sesión con 130.00 esperados se está cerrando y a la vez se registra en ella una venta de 50.00 en efectivo
- **THEN** la sesión se cierra con 130.00 esperados, y la venta responde 409 sin registrarse ni descontar stock

#### Scenario: Cobro que llega durante el cierre
- **WHEN** se cobran 40.00 en efectivo a un cliente mientras se cierra la caja del cobro
- **THEN** el cobro responde 409 y el cliente sigue debiendo lo mismo

#### Scenario: Retiro de una cuenta durante el cierre
- **WHEN** se retiran 200.00 de una cuenta hacia una caja que se está cerrando
- **THEN** el retiro responde 409 y el saldo de la cuenta no cambia

#### Scenario: Pago de planilla durante el cierre
- **WHEN** se paga un periodo de planilla desde una caja que se está cerrando
- **THEN** el pago responde 409 y el periodo sigue sin pagar

#### Scenario: Venta que llegó antes del cierre
- **WHEN** una venta de 50.00 en efectivo entra a una sesión con 130.00 esperados justo antes de que se cierre
- **THEN** el cierre espera a la venta y calcula 180.00 esperados
