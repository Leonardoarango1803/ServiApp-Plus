# Spec Delta

## ADDED Requirements

### Requirement: Devolución parcial de una venta
Un usuario con `VENTAS:ANULAR` SHALL registrar la devolución de parte de una venta detallada no anulada: líneas, cantidades, motivo y almacén al que vuelve el stock. Las cantidades MUST NOT superar lo vendido menos lo ya devuelto (422 `CANTIDAD_EXCEDE_VENDIDO`). El monto devuelto de cada línea es su importe proporcional después de descuentos y cupón. La devolución MUST devolver el stock.

#### Scenario: Cantidad mayor a lo vendido
- **WHEN** se intenta devolver 3 polos de una venta de 3 polos que ya tuvo 1 devuelto
- **THEN** el sistema responde 422 `CANTIDAD_EXCEDE_VENDIDO`

### Requirement: Reembolso de una devolución
La devolución SHALL reembolsar su monto. Si la venta tuvo pago a cuenta, primero se resta del saldo de su documento por cobrar; el resto se devuelve en efectivo, como egreso en la sesión de caja abierta del usuario.

#### Scenario: Devolución en efectivo
- **WHEN** un cajero con sesión abierta devuelve 1 de 3 polos de 35.00 de una venta pagada en efectivo
- **THEN** el stock del polo sube en 1 y su sesión registra un egreso de 35.00 con referencia a la devolución

#### Scenario: Devolución de una venta a cuenta
- **WHEN** se devuelve 50.00 de una venta de 80.00 a cuenta cuyo documento no tiene cobros
- **THEN** el saldo del documento por cobrar y el del cliente bajan en 50.00, y no hay egreso de caja

### Requirement: Devoluciones en la venta y los reportes
La venta SHALL conservar sus líneas y mostrar lo devuelto. Los reportes de ventas SHALL restar lo devuelto en la fecha de la devolución. Devolver todo lo que queda deja la venta `DEVUELTA`; anular una venta con devoluciones solo anula lo que queda.

#### Scenario: Reporte del día de la devolución
- **WHEN** el 2027-03-12 se devuelve 1 polo de 35.00 de una venta del 2027-03-10
- **THEN** el resumen de ventas del 2027-03-12 resta 35.00 y la venta del 2027-03-10 muestra 1 polo devuelto
