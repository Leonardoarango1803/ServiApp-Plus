# aplicacion/por-cobrar Specification

## Purpose
Permite que la tienda sepa quién le debe, cobre esas deudas y corrija un cobro equivocado, desde un celular o una computadora.

## ADDED Requirements

### Requirement: Ver quién debe
Quien tiene VENTAS:CUENTAS SHALL ver los clientes con deuda en la sede que se ve en la pantalla, con el total y lo vencido. Al abrir uno, MUST ver sus ventas pendientes con su número y vencimiento, y sus cobros, incluidos los anulados.

#### Scenario: Deuda vencida
- **WHEN** un cliente debe 100.00 que vencieron hace 10 días y 30.00 que vencen la próxima semana
- **THEN** la lista muestra 130.00 y dice que 100.00 ya vencieron

#### Scenario: Deuda en otra sede
- **WHEN** un cliente debe 300.00 en Centro y 100.00 en Norte, y se ve Norte
- **THEN** la lista muestra 100.00

#### Scenario: Nadie debe
- **WHEN** ningún cliente debe en la sede
- **THEN** la pantalla lo dice

### Requirement: Registrar un cobro
Quien tiene VENTAS:COBRAR SHALL cobrar toda la deuda o una parte, con un medio de pago activo que no sea a cuenta, a su sueldo ni en línea. El cobro MUST aplicarse desde la venta más antigua, o a la que se elija, y solo a ventas de la sede que se ve. El monto MUST NOT superar la deuda.

#### Scenario: Cobro en parte
- **WHEN** un cliente debe 100.00 de una venta y 50.00 de otra más nueva, y se cobran 120.00 en efectivo
- **THEN** la primera queda pagada, a la segunda le faltan 30.00 y entran 120.00 a la caja

#### Scenario: Una venta elegida
- **WHEN** se elige la venta más nueva y se cobran sus 50.00 por Yape
- **THEN** esa queda pagada y la otra conserva su deuda

#### Scenario: La deuda cambió
- **WHEN** otra persona cobra al mismo cliente antes de confirmar
- **THEN** el cobro que pasa de la deuda no se registra y la pantalla muestra lo que queda

#### Scenario: Persona que cobra sin ver las cuentas
- **WHEN** alguien con VENTAS:COBRAR y sin VENTAS:CUENTAS busca a un cliente
- **THEN** ve cuánto debe y puede cobrarle, sin el detalle de sus ventas

### Requirement: Un cobro, un solo registro
La pantalla MUST NOT registrar dos veces el mismo cobro si se toca dos veces Confirmar, se corta la conexión o se recarga la página.

#### Scenario: Se corta al confirmar
- **WHEN** el cobro se registra, la respuesta no llega y se toca "Comprobar"
- **THEN** la deuda baja una sola vez

### Requirement: Anular un cobro
Con VENTAS:ANULAR, la pantalla SHALL anular un cobro con motivo y decir antes cuánto vuelve a deber el cliente y de dónde sale el dinero. Lo cobrado por Yape o tarjeta MUST señalarse como algo que se devuelve a mano.

#### Scenario: Cobro en efectivo
- **WHEN** la encargada anula un cobro de 40.00 en efectivo cuya caja sigue abierta
- **THEN** el cliente vuelve a deber 40.00, salen de esa caja y el cobro queda como anulado

#### Scenario: Venta con cobros
- **WHEN** se intenta anular una venta a cuenta que ya tiene un cobro
- **THEN** la pantalla explica que primero se anula el cobro y permite abrirlo

#### Scenario: Cajero sin el permiso
- **WHEN** un cajero sin VENTAS:ANULAR abre un cobro
- **THEN** no ve la opción de anular
