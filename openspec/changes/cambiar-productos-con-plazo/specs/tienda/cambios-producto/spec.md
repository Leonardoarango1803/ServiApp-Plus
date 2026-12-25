## Purpose

Permite cambiar un producto vendido por otro en un solo paso, dentro del plazo de cada empresa, y mueve solo la diferencia de precio.

## ADDED Requirements

### Requirement: Cambio de un producto vendido
Un usuario con VENTAS:CREAR SHALL poder cambiar unidades de una línea de una venta detallada por uno o varios productos, con un motivo: talla, color o falla. En una sola operación, el sistema MUST registrar la devolución, regresar el stock, registrar una venta nueva unida a la original y descontar el stock de lo entregado. Si algo falla, MUST NOT cambiar nada.

#### Scenario: Cambio de talla
- **WHEN** un cajero cambia un polo M de 40.00 por el mismo polo en L, que hoy vale 40.00
- **THEN** el stock de M sube en 1 y el de L baja en 1, la venta nueva queda unida a la original y la caja no se mueve

#### Scenario: Sin stock de lo nuevo
- **WHEN** se intenta cambiar un polo M por uno L sin stock, con el stock negativo deshabilitado
- **THEN** el sistema rechaza el cambio, y la venta original y el stock no cambian

#### Scenario: Más unidades de las que quedan
- **WHEN** se intenta cambiar 2 polos de una línea de 2 que ya tuvo 1 devuelto
- **THEN** el sistema responde 422 `CANTIDAD_EXCEDE_VENDIDO`

#### Scenario: Solicitud repetida
- **WHEN** se envía dos veces el mismo cambio con la misma clave de idempotencia
- **THEN** se registra un solo cambio y las dos respuestas muestran la misma venta nueva

### Requirement: Diferencia de precio del cambio
Lo devuelto SHALL valer lo que el cliente pagó, con sus descuentos y su cupón. Por otra variante del mismo modelo en igual cantidad, la diferencia MUST ser la que hay entre los precios de hoy de las dos. Por otros productos, lo nuevo MUST valer su precio de hoy, con la mayor entre su promoción vigente y el descuento de personal, si la venta original lo tuvo. MUST NOT devolverse más de lo que se pagó, ni aceptarse precios, descuentos a mano o cupones.

#### Scenario: Comprado en oferta
- **WHEN** se cambia por otra talla un polo pagado a 30.00 en oferta, y hoy las dos tallas valen 40.00
- **THEN** la diferencia es 0.00

#### Scenario: Otro producto más caro
- **WHEN** se cambia un polo por el que se pagó 30.00 por una camisa que hoy vale 55.00
- **THEN** el cliente paga 25.00

#### Scenario: Otro producto más barato
- **WHEN** se cambia un polo por el que se pagó 30.00 por una gorra que hoy vale 20.00
- **THEN** la diferencia a favor del cliente es 10.00

### Requirement: Cálculo previo del cambio
Un usuario con VENTAS:CREAR SHALL poder calcular un cambio antes de registrarlo. La respuesta dice lo que vale lo devuelto, lo que vale lo nuevo, la diferencia y si hace falta autorización, sin guardar nada.

#### Scenario: Diferencia a favor del cliente
- **WHEN** un cajero sin VENTAS:ANULAR calcula un cambio con 10.00 a favor del cliente
- **THEN** la respuesta muestra esa diferencia e indica que requiere autorización, y no se guarda nada

### Requirement: Dinero del cambio
El sistema SHALL mover solo la diferencia. Si la paga el cliente, MUST cubrirse con medios de pago que no sean a cuenta ni descuento por planilla. Si es a favor del cliente, MUST bajar primero lo que debe por esa compra y devolver el resto en efectivo, salvo un pago en línea, que queda como reembolso pendiente.

#### Scenario: Diferencia pagada en efectivo
- **WHEN** un cajero con sesión abierta registra un cambio en el que el cliente paga 25.00 en efectivo
- **THEN** su sesión registra un ingreso de 25.00 y ningún egreso

#### Scenario: Compra que aún se debe
- **WHEN** la encargada registra un cambio con 10.00 a favor de un cliente que debe 80.00 por esa compra
- **THEN** su deuda baja a 70.00 y no sale efectivo

### Requirement: Permiso para devolver dinero en un cambio
Un cambio con diferencia a favor del cliente MUST exigir además VENTAS:ANULAR, también si solo reduce una deuda.

#### Scenario: Cajero con diferencia a favor del cliente
- **WHEN** un cajero sin VENTAS:ANULAR intenta registrar un cambio con 10.00 a favor del cliente
- **THEN** el sistema responde 403 y no cambia nada

#### Scenario: Completar con otro producto
- **WHEN** el mismo cajero agrega un producto de 12.00 y el cliente paga los 2.00 que faltan
- **THEN** el cambio se registra

### Requirement: Plazo para cambiar
El sistema SHALL permitir cambios hasta `PLAZO_CAMBIO_DIAS` días calendario después de la primera venta, según el valor de la sede o, si no tiene, el de la empresa. El valor inicial es 7, admite de 0 a 365 y con 0 solo se cambia el mismo día. Un cambio anterior MUST NOT renovar el plazo.

#### Scenario: Último día
- **WHEN** con un plazo de 7 días se cambia el 17 un producto vendido el 10
- **THEN** el cambio se registra

#### Scenario: Plazo vencido
- **WHEN** se intenta cambiar ese producto el 18
- **THEN** el sistema responde 422 `CAMBIO_FUERA_DE_PLAZO` con la fecha límite

#### Scenario: Segundo cambio
- **WHEN** un producto vendido el 10 se cambió el 15 y se intenta cambiar otra vez el 18
- **THEN** el sistema responde 422 `CAMBIO_FUERA_DE_PLAZO`

### Requirement: Productos que no se cambian
El sistema MUST rechazar el cambio de un producto cuya categoría, o una de sus categorías superiores, está en `CATEGORIAS_SIN_CAMBIO` (422 `CATEGORIA_SIN_CAMBIO`). También el de una venta cargada al sueldo, anulada o ya devuelta, y el de un producto que se vende por peso, volumen o largo (422 `CAMBIO_NO_PERMITIDO`).

#### Scenario: Categoría excluida
- **WHEN** la empresa puso "Ropa interior" en las categorías sin cambio y se intenta cambiar una prenda de esa categoría
- **THEN** el sistema responde 422 `CATEGORIA_SIN_CAMBIO`

#### Scenario: Compra cargada al sueldo
- **WHEN** se intenta cambiar una prenda de una venta pagada con "Descuento por planilla"
- **THEN** el sistema responde 422 `CAMBIO_NO_PERMITIDO`

### Requirement: Producto con falla
Una unidad que vuelve con motivo de falla MUST NOT quedar disponible para vender: su ingreso y su salida como merma se registran en la misma operación. Solo con ese motivo se puede entregar el mismo producto.

#### Scenario: Se entrega uno igual
- **WHEN** se cambia por falla una licuadora por otra igual, con 5 en stock
- **THEN** quedan 4 en stock, el kárdex muestra la unidad con falla como merma y la diferencia es 0.00

#### Scenario: Mismo producto sin falla
- **WHEN** se intenta cambiar una licuadora por otra igual con motivo color
- **THEN** el sistema rechaza el cambio con un error de validación
