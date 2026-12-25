## ADDED Requirements

### Requirement: Anulación de una venta con cambios
Una venta con un cambio de producto, sea la original o la nueva, MUST NOT anularse (409 `VENTA_CON_CAMBIOS`). SHALL poder devolverse lo que queda de ella.

#### Scenario: Se intenta anular la venta original
- **WHEN** se intenta anular una venta de la que ya se cambió un polo
- **THEN** el sistema responde 409 `VENTA_CON_CAMBIOS`, y la venta, el stock y la caja no cambian

#### Scenario: Se devuelve lo que queda
- **WHEN** la encargada devuelve el otro polo de esa venta
- **THEN** la devolución se registra y la venta queda `DEVUELTA`

### Requirement: Cambios de producto en los reportes
La venta nueva de un cambio MUST NOT contar en el número de ventas, el ticket promedio, las ventas por hora ni el uso del plan. Los totales del día del cambio SHALL variar solo en la diferencia. Los reportes por producto SHALL mostrar lo que volvió y lo que salió, y el reporte de ventas, de qué venta viene cada cambio.

#### Scenario: Día con un cambio
- **WHEN** en el día hubo 10 ventas por 500.00 y un cambio en el que el cliente pagó 25.00 en efectivo
- **THEN** el resumen muestra 10 ventas, un total de 525.00 y 25.00 más en efectivo, sin el medio `CAMBIO`

#### Scenario: Cambio sin diferencia
- **WHEN** se cambia un polo M por uno L del mismo precio
- **THEN** el total del día no varía y el reporte por producto resta el M y suma el L

## MODIFIED Requirements

### Requirement: Reembolso de una devolución
La devolución SHALL reembolsar su monto. Si la venta tuvo pago a cuenta, primero se resta del saldo de su documento por cobrar; si la venta viene de un cambio de producto, se busca esa deuda en la primera venta. El resto se devuelve en efectivo, como egreso en la sesión de caja abierta del usuario.

#### Scenario: Devolución en efectivo
- **WHEN** un cajero con sesión abierta devuelve 1 de 3 polos de 35.00 de una venta pagada en efectivo
- **THEN** el stock del polo sube en 1 y su sesión registra un egreso de 35.00 con referencia a la devolución

#### Scenario: Devolución de una venta a cuenta
- **WHEN** se devuelve 50.00 de una venta de 80.00 a cuenta cuyo documento no tiene cobros
- **THEN** el saldo del documento por cobrar y el del cliente bajan en 50.00, y no hay egreso de caja

#### Scenario: Devolución de algo que vino de un cambio
- **WHEN** un cliente debe 80.00 por una compra a cuenta, cambió su prenda por otra de igual valor y después la devuelve
- **THEN** su deuda baja en 80.00 y no hay egreso de caja
