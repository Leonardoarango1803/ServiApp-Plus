# aplicacion/ventas

## ADDED Requirements

### Requirement: Devolver productos de una venta
Quien tiene VENTAS:ANULAR SHALL poder devolver parte o todo de una venta vigente, con motivo. Antes de confirmar, la pantalla MUST mostrar cuánto baja de la deuda del cliente y cuánto sale en efectivo, según el backend. MUST NOT permitir más de lo que queda por devolver. Una venta cargada al sueldo MUST ofrecer solo anularla.

#### Scenario: Una de tres
- **WHEN** se devuelve 1 de 3 polos de 35.00 de una venta pagada en efectivo
- **THEN** la pantalla dice que salen 35.00 de la caja y, al confirmar, la venta muestra 1 devuelto

#### Scenario: Venta a cuenta
- **WHEN** se devuelven 50.00 de una venta de 80.00 a cuenta, sin cobros
- **THEN** la pantalla dice que el cliente deja de deber 50.00 y que no sale efectivo

#### Scenario: Pagada con Yape
- **WHEN** se devuelve un producto de una venta pagada con Yape
- **THEN** la pantalla avisa que el dinero sale en efectivo de la caja

#### Scenario: Ya se devolvió una parte
- **WHEN** de 3 polos ya se devolvió 1
- **THEN** la pantalla permite devolver hasta 2

#### Scenario: Sin caja abierta
- **WHEN** hay que entregar efectivo, la sede exige caja y no hay ninguna abierta
- **THEN** no se puede confirmar y la pantalla dice por qué

#### Scenario: Cajero sin el permiso
- **WHEN** un cajero sin VENTAS:ANULAR abre una venta
- **THEN** no ve la opción de devolver

### Requirement: Una devolución, un solo registro
La pantalla MUST NOT registrar dos veces la misma devolución si se toca dos veces Confirmar, se corta la conexión o se recarga la página.

#### Scenario: Se corta al confirmar
- **WHEN** la devolución se registra, la respuesta no llega y se toca "Comprobar"
- **THEN** la caja tiene una sola salida y la venta muestra una sola devolución

### Requirement: Vender a alguien del equipo
La pantalla SHALL permitir elegir como comprador a alguien del equipo, aplicar o quitar su descuento de personal y cargar todo o parte a su sueldo. MUST NOT mostrar su sueldo ni lo que debe. "A su sueldo" MUST aparecer solo con alguien del equipo elegido.

#### Scenario: Con descuento y a su sueldo
- **WHEN** la sede da 10 % al personal y Melany lleva una prenda de 50.00 cargada a su sueldo
- **THEN** la venta se registra por 45.00 a nombre de Melany y la caja no cambia

#### Scenario: Supera su próximo pago
- **WHEN** lo que Melany tiene por descontar pasa de su próximo pago
- **THEN** la venta se registra y la pantalla lo avisa después, sin montos

#### Scenario: Se cambia a un cliente
- **WHEN** se había elegido a Melany y se elige a un cliente
- **THEN** la venta deja de tener el descuento de personal y el medio "A su sueldo"

### Requirement: Rebajar una línea
Con VENTAS:DESCONTAR, la pantalla SHALL permitir descontar un monto de una línea, sin pasar de su importe. Si reemplaza una promoción o el descuento de personal, MUST decirlo antes de aplicarla. Cambiar la cantidad MUST quitar la rebaja y avisarlo.

#### Scenario: Rebaja
- **WHEN** la encargada rebaja 5.00 a una prenda de 50.00
- **THEN** la línea y el total muestran 45.00

#### Scenario: Línea con promoción
- **WHEN** rebaja una línea que tiene un 3x2
- **THEN** la pantalla avisa que pierde el 3x2 antes de aplicar la rebaja

#### Scenario: Sin permiso
- **WHEN** un cajero sin VENTAS:DESCONTAR arma una venta
- **THEN** no ve "Rebajar"

### Requirement: Usar un cupón
Con el módulo de precios, la pantalla SHALL aceptar un cupón y mostrar su descuento. Si no se aplica, MUST decir el motivo y MUST NOT cobrar hasta que se quite o se cumpla la condición.

#### Scenario: Cupón válido
- **WHEN** se agrega "BIENVENIDO10", de 10 %, a una venta de 80.00
- **THEN** la pantalla muestra 8.00 de descuento y un total de 72.00

#### Scenario: Falta para el mínimo
- **WHEN** el cupón pide 50.00 y la venta suma 40.00
- **THEN** la pantalla dice que faltan 10.00 y Cobrar queda deshabilitado
