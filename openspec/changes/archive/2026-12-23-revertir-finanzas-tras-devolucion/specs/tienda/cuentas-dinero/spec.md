## ADDED Requirements

### Requirement: Reversión de una venta con devoluciones
Al anular una venta que tuvo devoluciones reembolsadas en efectivo, Finanzas SHALL revertir por cada medio solo lo que queda tras descontar lo ya reembolsado. Lo reembolsado se descuenta primero de los medios de efectivo y luego de los demás medios, salvo los a cuenta y los en línea, en el orden de los pagos, igual que en la caja. Un medio con resto menor que su ingreso MUST revertir solo ese resto, y uno sin resto MUST NOT mover su cuenta.

#### Scenario: Venta con Yape y devolución en efectivo
- **WHEN** una venta de 100.00 pagada por Yape, asociado a "BCP Tienda", tiene una devolución de 30.00 reembolsada en efectivo y luego se anula
- **THEN** "BCP Tienda" registra un egreso de reversión de 70.00 con la referencia a la venta, su saldo queda 30.00 por encima del inicial y la caja tiene un egreso de 30.00 en efectivo por la devolución

#### Scenario: Pago mixto con efectivo
- **WHEN** una venta de 100.00 pagada con 50.00 en efectivo y 50.00 por Yape, asociado a "BCP Tienda", tiene una devolución de 30.00 en efectivo y luego se anula
- **THEN** "BCP Tienda" registra un egreso de reversión de 50.00 y la caja registra en la anulación un egreso de 20.00 en efectivo

#### Scenario: Medio sin resto
- **WHEN** una venta de 100.00 pagada con 50.00 por Yape, asociado a "BCP Tienda", y 50.00 por transferencia, asociada a "BBVA Tienda", tiene una devolución de 60.00 en efectivo y luego se anula
- **THEN** "BCP Tienda" no registra ninguna reversión y "BBVA Tienda" registra un egreso de reversión de 40.00

#### Scenario: Venta con tarjeta y devolución en efectivo
- **WHEN** el 2026-12-03 una venta de 40.00 con tarjeta en una cuenta TARJETA tiene una devolución de 10.00 en efectivo y luego se anula
- **THEN** el grupo por liquidar del 2026-12-03 baja en 30.00, no en 40.00

#### Scenario: Venta sin devoluciones
- **WHEN** se anula una venta de 50.00 pagada por Yape, asociado a "BCP Tienda", que no tuvo devoluciones
- **THEN** "BCP Tienda" registra un egreso de reversión de 50.00, como antes
