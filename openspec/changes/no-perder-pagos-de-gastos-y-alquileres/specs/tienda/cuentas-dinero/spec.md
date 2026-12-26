## ADDED Requirements

### Requirement: Entradas automáticas a una cuenta que se desactiva
Una venta, un cobro o un reporte del día MUST NOT registrar una entrada en una cuenta inactiva. Si la cuenta se desactiva mientras la operación espera, esta SHALL registrarse como si su medio de pago no tuviera cuenta asociada.

#### Scenario: Venta durante la desactivación
- **WHEN** se desactiva una cuenta con saldo 0.00 y a la vez entra una venta de 40.00 con su medio de pago
- **THEN** la venta queda registrada, la cuenta queda inactiva y su saldo sigue en 0.00
