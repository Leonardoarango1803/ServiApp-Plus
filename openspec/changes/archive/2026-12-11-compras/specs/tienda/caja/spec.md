# Spec Delta

## ADDED Requirements

### Requirement: Pagos y gastos registrados por compras
Las compras SHALL registrar en la sesión abierta de quien opera tres tipos de egreso: pagos de compras al contado, abonos a proveedores y gastos de recepción. Cada egreso lleva su categoría, su naturaleza (COMPRA_MERCADERIA o GASTO), el proveedor si lo hay y la referencia a la compra, el abono o la recepción. Siguen la regla EFECTIVO_INSUFICIENTE. Sus anulaciones MUST registrarse como reversiones de esa naturaleza.

#### Scenario: Compra pagada desde la caja
- **WHEN** se registra una compra de 150.00 pagada desde una sesión con 400.00 de efectivo esperado
- **THEN** la sesión registra un egreso COMPRA_MERCADERIA de 150.00 con el proveedor y la referencia a la compra, y el efectivo esperado baja a 250.00

#### Scenario: Flete de la encomienda
- **WHEN** se registra un gasto de recepción de 25.00 en "Pago de encomienda" desde la caja
- **THEN** la sesión registra un egreso GASTO de 25.00 con referencia a la recepción y el resumen lo suma al gasto del negocio

#### Scenario: Anulación de un abono pagado en caja
- **WHEN** se anula un abono de 200.00 que salió de la caja y la sesión abierta registra la reversión
- **THEN** el resumen ya no cuenta esos 200.00 en COMPRA_MERCADERIA y el efectivo esperado sube en 200.00

#### Scenario: Pago mayor que el efectivo
- **WHEN** en modo DETALLADO se intenta pagar una compra con 500.00 desde una sesión con 300.00 de efectivo esperado
- **THEN** el sistema rechaza la compra con la regla EFECTIVO_INSUFICIENTE
