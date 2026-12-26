# tienda/ventas Specification

## Purpose
Registra los ingresos por ventas de forma flexible: desde el simple reporte del total vendido en el día, separado por medio de pago, hasta la venta detallada producto por producto que descuenta el inventario.

## Requirements

### Requirement: Modo de registro de ventas
Cada empresa (o sede) SHALL configurar su modo de ventas: REPORTE_DIARIO, DETALLADO o AMBOS. El sistema MUST aceptar solo los tipos de registro permitidos por el modo vigente.

#### Scenario: Modo solo reporte diario
- **WHEN** una empresa en modo REPORTE_DIARIO intenta registrar una venta detallada
- **THEN** el sistema rechaza la operación indicando el modo configurado

### Requirement: Reporte diario de ventas
En modo REPORTE_DIARIO o AMBOS el sistema SHALL registrar por sede y fecha el total vendido desglosado por medio de pago (efectivo, Yape, tarjeta, a cuenta y los medios propios de la empresa) con observaciones. La suma del desglose MUST igualar el total. Los cierres de caja en modo REPORTE_DIARIO MUST sumar sus montos al reporte del día, creándolo si no existe, y cada aporte MUST quedar en el historial del reporte con su sesión de origen, en la fecha de apertura de esa sesión.

#### Scenario: Reporte cuadrado
- **WHEN** se registra un reporte del día con efectivo 800, Yape 350, tarjeta 200 y a cuenta 150
- **THEN** el sistema guarda el reporte con total 1500

#### Scenario: Reporte descuadrado
- **WHEN** se registra un total de 1500 con un desglose que suma 1450
- **THEN** el sistema rechaza el reporte indicando la diferencia de 50

#### Scenario: Reporte duplicado
- **WHEN** se registra un segundo reporte para la misma sede y fecha
- **THEN** el sistema rechaza el registro y permite corregir el existente con historial del cambio

#### Scenario: Reporte alimentado por el cierre de caja
- **WHEN** en modo REPORTE_DIARIO no existe reporte del día y se cierra una sesión de caja con ventas en efectivo calculadas de 1938.00 y Yape declarado de 594.00
- **THEN** se crea el reporte del día con efectivo 1938.00, Yape 594.00 y total 2532.00, y su historial indica la sesión de origen

### Requirement: Venta detallada
En modo DETALLADO o AMBOS el sistema SHALL registrar ventas con número correlativo por sede, fecha y hora, cliente opcional, líneas (producto, cantidad, precio unitario, descuento manual) y uno o varios pagos. Al confirmarse MUST descontar el stock del almacén configurado para la venta.

#### Scenario: Venta con pago mixto
- **WHEN** se confirma una venta de 2 martillos a 25.00 pagada con 30.00 en efectivo y 20.00 por Yape
- **THEN** la venta queda con total 50.00, el stock de la tienda baja en 2 y se asigna el siguiente correlativo

#### Scenario: Pago incompleto
- **WHEN** los pagos suman menos que el total y ninguno es "a cuenta"
- **THEN** el sistema rechaza la venta indicando el saldo pendiente

#### Scenario: Stock insuficiente en tienda
- **WHEN** se intenta vender un producto sin stock en TIENDA y el stock negativo está deshabilitado
- **THEN** el sistema rechaza la línea e informa en qué almacenes hay stock

### Requirement: Registro básico de clientes
El sistema SHALL permitir registrar clientes con tipo y número de documento (DNI, RUC u otro), nombre y teléfono, únicos por documento dentro de la empresa, para asociarlos a ventas.

#### Scenario: Cliente nuevo desde la venta
- **WHEN** se registra un cliente con DNI 45678912 durante una venta
- **THEN** el cliente queda disponible para futuras ventas de la empresa

### Requirement: Ventas a cuenta
Un pago "a cuenta" SHALL exigir un cliente identificado, respetar su límite de crédito y generar un documento por cobrar por el monto a cuenta que aumenta el saldo pendiente del cliente.

#### Scenario: Venta a cuenta sin cliente
- **WHEN** se registra un pago a cuenta sin cliente
- **THEN** el sistema rechaza la venta indicando que el cliente es obligatorio

#### Scenario: Venta a cuenta con cliente
- **WHEN** se registra una venta de 80.00 con 80.00 a cuenta para un cliente sin límite de crédito
- **THEN** la venta se confirma, se genera un documento por cobrar de 80.00 y el saldo del cliente aumenta en 80.00

### Requirement: Anulación de ventas
El sistema SHALL permitir anular una venta detallada con motivo y usuario autorizado; la anulación MUST devolver el stock y conservar la venta original marcada como ANULADA. El correlativo MUST NOT reutilizarse. Si la venta tuvo pagos en efectivo, MUST registrar el egreso en la caja. Una venta con cobros vigentes en su documento por cobrar MUST NOT anularse; sin cobros, MUST anular el documento y restar su monto del saldo del cliente.

#### Scenario: Anulación
- **WHEN** un usuario con permiso VENTAS:ANULAR anula una venta de 2 unidades
- **THEN** la venta queda ANULADA, el stock aumenta en 2 y el correlativo sigue reservado

#### Scenario: Anulación con efectivo y caja abierta
- **WHEN** un cajero con sesión abierta anula una venta que tuvo 30.00 en efectivo
- **THEN** la venta queda ANULADA y su sesión registra un egreso de 30.00 con referencia a la anulación

#### Scenario: Anulación de venta a cuenta sin cobros
- **WHEN** se anula una venta con 80.00 a cuenta cuyo documento no tiene cobros
- **THEN** la venta y su documento por cobrar quedan ANULADOS y el saldo del cliente disminuye en 80.00

#### Scenario: Anulación de venta a cuenta con cobros
- **WHEN** se intenta anular una venta cuyo documento por cobrar tiene un cobro vigente de 30.00
- **THEN** el sistema rechaza la anulación con el código VENTA_CON_COBROS indicando los cobros que deben anularse primero

### Requirement: Resumen de ventas
El sistema SHALL ofrecer un resumen por rango de fechas y sede con total vendido y total por medio de pago, combinando reportes diarios y ventas detalladas sin contar dos veces el mismo día cuando una sede usa ambos modos. Las ventas sin registro clasificadas en los cierres de caja MUST sumarse al efectivo del día y mostrarse por separado de las ventas registradas.

#### Scenario: Resumen en modo AMBOS
- **WHEN** una sede en modo AMBOS tiene ventas detalladas y además un reporte diario del mismo día
- **THEN** el resumen usa el reporte diario como total de ese día y muestra la diferencia con las ventas detalladas

#### Scenario: Resumen con ventas sin registro
- **WHEN** una sede en modo DETALLADO tiene en el día ventas registradas en efectivo por 1648.00 y un cierre que clasificó 290.00 como venta sin registro
- **THEN** el resumen del día muestra efectivo 1938.00, con 1648.00 registradas y 290.00 sin registro

### Requirement: Precio preferencial para el personal
Una venta detallada SHALL poder indicar un empleado ACTIVO y pedir que se le aplique el descuento de personal. En ese caso, cada línea recibe como descuento el porcentaje DESCUENTO_PERSONAL de la sede sobre su importe; por defecto es 0. Aplicarlo es opcional en cada venta, y un usuario con VENTAS:DESCONTAR MAY reemplazar ese descuento en una línea por un descuento manual. Si la línea también tiene una promoción vigente, MUST recibir el mayor de los dos descuentos, sin sumarlos.

#### Scenario: Prenda con descuento de personal
- **WHEN** DESCUENTO_PERSONAL es 20 y Melany compra una prenda de 50.00 con el descuento de personal aplicado
- **THEN** la línea tiene un descuento de 10.00 y la venta suma 40.00

#### Scenario: Sin aplicar el descuento
- **WHEN** Melany compra la misma prenda sin pedir el descuento de personal
- **THEN** la venta suma 50.00

#### Scenario: Descuento de personal contra promoción
- **WHEN** DESCUENTO_PERSONAL es 20 y Melany compra con el descuento de personal una prenda de 50.00 que tiene una promoción de 15 %
- **THEN** la línea tiene el descuento de personal de 10.00, sin promoción

#### Scenario: Promoción mayor que el descuento de personal
- **WHEN** DESCUENTO_PERSONAL es 20 y Melany compra con el descuento de personal 3 jabones de 4.50 con un 3x2 vigente
- **THEN** la línea recibe el 3x2 con descuento 4.50

### Requirement: Consumo del personal con descuento por planilla
Un pago con el medio "Descuento por planilla" SHALL exigir que la venta indique un empleado ACTIVO y que el módulo PERSONAL tenga acceso efectivo. El monto pagado con ese medio crea un cargo CONSUMO del empleado con referencia a la venta, y no mueve la caja.

Al anular la venta, el cargo MUST anularse si no tiene descuentos; si ya se descontó en algún periodo, la anulación se rechaza con la regla CONSUMO_DESCONTADO.

#### Scenario: Prenda a descontar de la semana
- **WHEN** Melany se lleva una prenda de 40.00 y paga con "Descuento por planilla"
- **THEN** Melany tiene un cargo CONSUMO de 40.00 pendiente, con referencia a la venta

#### Scenario: Sin empleado
- **WHEN** se intenta pagar con "Descuento por planilla" una venta sin empleado
- **THEN** el sistema rechaza la venta con un error de validación

#### Scenario: Anulación de un consumo ya descontado
- **WHEN** se intenta anular la venta de un consumo que ya se descontó en un periodo confirmado
- **THEN** el sistema rechaza la anulación con la regla CONSUMO_DESCONTADO

### Requirement: Consumo del personal en el reporte diario
En modo REPORTE_DIARIO o AMBOS, un usuario con VENTAS:CREAR SHALL registrar un consumo del personal con sede, fecha, empleado ACTIVO, monto y descripción. El consumo crea un cargo CONSUMO y MUST sumarse al reporte diario de esa fecha en el medio "Descuento por planilla", creando el reporte si no existe. Anular el consumo sigue la regla CONSUMO_DESCONTADO.

#### Scenario: Consumo anotado en el día
- **WHEN** en modo REPORTE_DIARIO se registra que Anyi se llevó una blusa por 25.00
- **THEN** Anyi tiene un cargo CONSUMO de 25.00 y el reporte del día muestra 25.00 en "Descuento por planilla"

### Requirement: Promociones y cupón en la venta detallada
Con el módulo PRECIOS activo, la venta detallada SHALL aplicar a cada línea la promoción vigente y MAY llevar un cupón. La línea MUST guardar la promoción aplicada. La venta MUST guardar el cupón y su descuento aparte de los descuentos de línea, con total = subtotal − descuentos de línea − descuento del cupón. Sin el módulo PRECIOS activo, una venta con cupón MUST rechazarse con 422 `CUPONES_NO_DISPONIBLES`.

#### Scenario: Venta confirmada con cupón
- **WHEN** se confirma una venta de 2 polos de 40.00 durante "Fiestas Patrias" (15 %) con el cupón "BIENVENIDO10" (10 %, mínimo 50.00) y 61.20 en efectivo
- **THEN** la venta guarda subtotal 80.00, descuento de línea 12.00, cupón "BIENVENIDO10" con descuento 6.80 y total 61.20, y el cupón suma un uso

#### Scenario: Cupón sin el módulo
- **WHEN** el módulo PRECIOS está inactivo y se confirma una venta con cupón
- **THEN** el sistema rechaza la venta con 422 `CUPONES_NO_DISPONIBLES`

### Requirement: Cálculo previo de la venta
Un usuario con VENTAS:CREAR SHALL calcular una venta detallada antes de confirmarla. El cálculo previo devuelve las líneas con su promoción y descuento, el resultado del cupón y los totales, sin guardar la venta, sin pedir pagos y sin mover stock. Si el cupón no es válido, MUST devolver el motivo sin rechazar la solicitud.

#### Scenario: Cálculo previo con promoción y cupón
- **WHEN** se calcula una venta de 2 polos de 40.00 durante "Fiestas Patrias" (15 %) con el cupón "BIENVENIDO10"
- **THEN** la respuesta muestra la línea con descuento 12.00 y la promoción, el cupón con descuento 6.80 y total 61.20, y no se guarda nada

#### Scenario: Cálculo previo con cupón no válido
- **WHEN** se calcula una venta de 40.00 con "BIENVENIDO10"
- **THEN** la respuesta muestra el cupón no aplicado con motivo `MONTO_MINIMO` y total 40.00

### Requirement: Anulación de una venta con cupón
Al anular una venta detallada que tuvo cupón, el sistema SHALL liberar su uso, y la venta anulada MUST dejar de contar para el límite del cupón y para el reporte de promociones.

#### Scenario: Anulación libera el cupón
- **WHEN** un cupón con límite de 100 usos está en 100 ventas y se anula una de ellas
- **THEN** el cupón vuelve a tener un uso disponible

### Requirement: Descuentos del día en el reporte diario
El reporte diario SHALL poder registrar y corregir el total de descuentos otorgados en el día. Ese monto es declarado, MUST ser mayor o igual a 0, es informativo y no forma parte del cuadre. Por defecto es 0.

#### Scenario: Descuentos del día
- **WHEN** se registra un reporte con total 1500, el desglose cuadrado y descuentos 45.00
- **THEN** el reporte se guarda con total 1500 y descuentos 45.00

#### Scenario: Descuentos negativos
- **WHEN** se registra un reporte con descuentos −5.00
- **THEN** el sistema rechaza el reporte con un error de validación en descuentos

### Requirement: Descuentos en el resumen de ventas
El resumen de ventas SHALL mostrar los descuentos de cada día. En un día cuyo total sale del reporte diario, son los declarados en él. En otro caso, son los descuentos de línea y de cupón de las ventas detalladas no anuladas.

#### Scenario: Descuentos en el resumen
- **WHEN** una sede en modo DETALLADO tiene en el día ventas no anuladas con 120.00 de descuentos de línea y 15.00 de cupones
- **THEN** el resumen del día muestra descuentos 135.00

#### Scenario: Día con reporte diario
- **WHEN** una sede en modo AMBOS tiene un reporte diario con descuentos 45.00 y ventas detalladas con 30.00 de descuentos
- **THEN** el resumen del día muestra descuentos 45.00

### Requirement: Venta de un pedido web
Al entregarse un pedido web, el sistema SHALL registrar una venta detallada con origen `WEB` y el número del pedido. Esa venta MUST usar los precios, descuentos, promociones y cupón guardados en el pedido, sin recalcularlos con los precios del día. La venta de un pedido sigue las reglas de cualquier venta detallada en cuanto a stock, caja y anulación.

#### Scenario: Precio cambiado después del pedido
- **WHEN** la gaseosa costaba 5.50 al registrar el pedido y vale 6.00 el día de la entrega
- **THEN** la venta del pedido se registra a 5.50

### Requirement: Cargo de envío en la venta
La venta de un pedido web SHALL poder llevar un cargo de envío (≥ 0), que forma parte del total: total = subtotal − descuentos de línea − descuento del cupón + cargo de envío. El cargo de envío MUST mostrarse aparte en la venta y MUST incluirse en los pagos y en la caja. MUST NOT contarse como venta de productos en los reportes por producto, en la rentabilidad ni en el prorrateo del cupón.

#### Scenario: Venta con cargo de envío
- **WHEN** se entrega un pedido de 3 gaseosas de 5.50 con envío 8.00
- **THEN** la venta tiene subtotal 16.50, cargo de envío 8.00, total 24.50, origen `WEB` y el número del pedido

#### Scenario: Envío fuera de los reportes por producto
- **WHEN** se consulta el reporte de ventas por producto del día de esa venta
- **THEN** las gaseosas suman 16.50 y el cargo de envío no aparece como producto

#### Scenario: Anulación de la venta de un pedido
- **WHEN** se anula la venta de un pedido entregado
- **THEN** el stock vuelve al almacén, el cupón se libera y el pedido muestra que su venta fue anulada

### Requirement: Canal de la venta
Toda venta detallada SHALL guardar su canal: `MOSTRADOR` para las ventas registradas en el sistema, y el canal del pedido, `WHATSAPP` o `WEB`, para las ventas de pedidos web. Las ventas existentes MUST quedar como `MOSTRADOR`. El resumen de ventas SHALL poder filtrarse y agruparse por canal.

#### Scenario: Resumen por canal
- **WHEN** en el día hubo ventas de mostrador por 500.00, de pedidos por WhatsApp por 120.00 y de compras en la página por 80.00
- **THEN** el resumen agrupado por canal muestra MOSTRADOR 500.00, WHATSAPP 120.00 y WEB 80.00

### Requirement: Pago en línea en la venta de un pedido
Al entregar un pedido pagado en línea, la venta SHALL registrar un pago con el medio `PAGO_EN_LINEA` por el neto cobrado, con la referencia del cobro. Ese pago no se puede cambiar al entregar. Solo un saldo pendiente, si lo hay, se paga con otros medios. El pago en línea MUST NOT sumarse al efectivo de la caja.

#### Scenario: Entrega de un pedido pagado
- **WHEN** se entrega un pedido pagado en línea por 69.20
- **THEN** la venta tiene un pago `PAGO_EN_LINEA` de 69.20 con la referencia del cobro, y el efectivo de la caja no cambia

### Requirement: Anulación de una venta pagada en línea
Anular la venta de un pedido pagado en línea SHALL NOT reembolsar el cobro de forma automática. La respuesta MUST indicar que el cobro sigue aprobado y que el reembolso se hace aparte.

#### Scenario: Anular sin reembolso automático
- **WHEN** se anula la venta de un pedido pagado en línea
- **THEN** el stock vuelve, el cobro sigue `APROBADO` y la respuesta avisa que falta el reembolso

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

### Requirement: Ventas por hora en el resumen
El resumen de ventas SHALL mostrar, por cada hora de Lima (0 a 23) con ventas detalladas no anuladas o devoluciones, el total neto, el número de ventas y el monto devuelto. En un rango de varios días, cada hora suma la de todos los días. MUST respetar los mismos filtros de fechas, sede y canal que el resumen, y las sedes del usuario.

#### Scenario: Un día con ventas en dos horas
- **WHEN** en el día se venden 40.00 a las 09:10, 60.00 a las 09:59 y 25.00 a las 18:00
- **THEN** el resumen muestra la hora 9 con 100.00 y 2 ventas, y la hora 18 con 25.00 y 1 venta

#### Scenario: Hora de Lima
- **WHEN** se registra una venta de 30.00 a las 23:30 de Lima del 2027-03-10
- **THEN** el resumen del 2027-03-10 la muestra en la hora 23, y el del 2027-03-11 no la muestra

#### Scenario: Devolución en otra hora
- **WHEN** a las 10:00 se vende 80.00 y a las 16:00 se devuelven 30.00 de esa venta
- **THEN** la hora 10 muestra 80.00 y 1 venta, y la hora 16 muestra −30.00, 0 ventas y 30.00 devueltos

#### Scenario: Venta anulada
- **WHEN** se anula una venta de 50.00 registrada a las 11:00
- **THEN** la hora 11 no la cuenta en su total ni en su número de ventas

#### Scenario: Varios días
- **WHEN** a las 12:00 se venden 20.00 un día y 35.00 al día siguiente, y se pide el resumen de los dos días
- **THEN** la hora 12 muestra 55.00 y 2 ventas

#### Scenario: Usuario de una sede
- **WHEN** un usuario con acceso solo a la sede Norte pide el resumen, y a las 15:00 vendieron la sede Centro y la sede Norte
- **THEN** la hora 15 solo cuenta lo vendido en Norte

### Requirement: Ventas sin hora en el resumen
El resumen SHALL informar la parte del total que no tiene hora, igual al total del resumen menos la suma de sus horas. MUST NOT repartirla ni estimar su hora.

#### Scenario: Tienda que anota el total del día
- **WHEN** una sede en modo REPORTE_DIARIO declara 420.00 y no tiene ventas detalladas
- **THEN** el resumen no trae horas y muestra 420.00 sin hora

#### Scenario: Ventas sin registro
- **WHEN** en el día hay ventas detalladas por 1648.00 y 290.00 clasificados como venta sin registro
- **THEN** las horas suman 1648.00 y quedan 290.00 sin hora

#### Scenario: Reporte diario y ventas detalladas
- **WHEN** una sede en modo AMBOS tiene ventas detalladas por 300.00 y un reporte diario de 380.00 del mismo día
- **THEN** las horas suman 300.00 y quedan 80.00 sin hora

### Requirement: Consumos, reportes y claves de otra sede
Un usuario sin acceso a la sede de un consumo del personal o de un reporte diario MUST recibir 403 `SEDE_NO_PERMITIDA` al anularlo o corregirlo, sin que cambien el consumo, el cargo del empleado ni el reporte. Repetir una `Idempotency-Key` usada en una venta de otra sede MUST responder lo mismo y MUST NOT mostrar esa venta.

#### Scenario: Corregir el reporte de otra tienda
- **WHEN** un usuario de NORTE corrige el reporte diario de CENTRO
- **THEN** recibe 403, y el reporte conserva sus montos y su historial

#### Scenario: Anular un consumo de otra tienda
- **WHEN** un usuario de NORTE anula un consumo del personal de CENTRO
- **THEN** recibe 403 y el empleado conserva el descuento

### Requirement: Modo de ventas de toda la empresa
Cambiar el modo de ventas sin indicar una sede SHALL exigir acceso a todas las sedes, también desde la configuración de parámetros. Sin él MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Cambiarlo en una sede propia sigue exigiendo solo el permiso.

#### Scenario: Cambio para toda la empresa desde una tienda
- **WHEN** un usuario de NORTE cambia el modo de ventas sin indicar sede
- **THEN** recibe 403 y las demás tiendas siguen registrando ventas como antes

### Requirement: Aportes a la vez al reporte diario
El reporte de una sede y una fecha SHALL conservar todos los consumos del personal, sus anulaciones y los cierres de caja, aunque se registren a la vez. Corregir el reporte MUST conservar los consumos registrados mientras se corregía. Cada cambio MUST quedar en el historial con el estado que encontró.

#### Scenario: Dos consumos a la vez
- **WHEN** en una sede con el reporte del día ya creado se registran a la vez un consumo de 25.00 y otro de 40.00
- **THEN** el reporte suma 65.00 más en "Descuento por planilla" y en el total

#### Scenario: Dos consumos a la vez en un día sin reporte
- **WHEN** el día no tiene reporte y se registran a la vez un consumo de 25.00 y otro de 40.00
- **THEN** los dos se registran y hay un solo reporte, con 65.00 en "Descuento por planilla"

#### Scenario: Cierre de caja durante un consumo
- **WHEN** una caja se cierra y aporta 300.00 en efectivo mientras se registra un consumo de 25.00 del mismo día
- **THEN** el reporte suma 300.00 en efectivo y 25.00 en "Descuento por planilla"

#### Scenario: Corrección durante un consumo
- **WHEN** se corrige el reporte del día mientras se registra un consumo de 25.00
- **THEN** el reporte queda con los montos corregidos y los 25.00 del consumo

### Requirement: Ventas, devoluciones y anulaciones a la vez
Vender, devolver y anular SHALL poder hacerse a la vez con el mismo cliente, la misma caja y los mismos productos sin que la base de datos cancele ninguna por esperarse entre sí. Si una necesita lo que usa la otra, MUST esperar a que termine.

#### Scenario: Venta y devolución del mismo cliente
- **WHEN** se vende a cuenta a un cliente mientras se registra la devolución de otra venta suya del mismo producto
- **THEN** las dos operaciones terminan bien, y el saldo y el stock reflejan ambas

#### Scenario: Venta y anulación en la misma caja
- **WHEN** se vende en efectivo un producto mientras se anula en la misma caja otra venta del mismo producto
- **THEN** las dos operaciones terminan bien, y la caja y el stock reflejan ambas

### Requirement: Permiso para el descuento a mano
Una venta detallada con un descuento manual mayor que cero en una línea, o con un precio unitario menor al vigente en la sede, MUST exigir el permiso VENTAS:DESCONTAR, además de VENTAS:CREAR. El cálculo previo MUST exigir lo mismo. Las promociones, los cupones y el descuento de personal no lo piden.

#### Scenario: Cajero sin el permiso descuenta
- **WHEN** un usuario con VENTAS:CREAR y sin VENTAS:DESCONTAR registra una venta de 50.00 con un descuento manual de 5.00
- **THEN** el sistema responde 403 y no se registra la venta, el pago ni la salida de stock

#### Scenario: Precio menor al vigente
- **WHEN** ese usuario registra a 45.00 un producto cuyo precio vigente en la sede es 50.00, sin descuento
- **THEN** el sistema responde 403 y no se registra la venta

#### Scenario: Cálculo previo con descuento
- **WHEN** ese usuario pide el cálculo previo de una venta con un descuento manual de 5.00
- **THEN** el sistema responde 403

#### Scenario: Venta con promoción y descuento de personal
- **WHEN** ese usuario registra una venta con un producto en promoción y el descuento de personal de una compañera
- **THEN** la venta se registra con esos descuentos

#### Scenario: Usuario con el permiso
- **WHEN** un usuario con VENTAS:CREAR y VENTAS:DESCONTAR registra una venta de 50.00 con un descuento manual de 5.00
- **THEN** la venta se registra con total 45.00

### Requirement: Aviso de deuda del personal
Cuando una compra se carga al sueldo de un empleado, el sistema SHALL avisar si sus cargos pendientes, sumados a esa compra, superan su próximo pago estimado. El aviso aparece al registrar la venta o el consumo del personal. El cálculo previo MUST NOT traerlo, porque permitiría averiguar el sueldo sin registrar nada. MUST NOT impedir la operación ni mostrar el sueldo, el pago estimado o la deuda.

#### Scenario: Deuda mayor al próximo pago
- **WHEN** una empleada con sueldo semanal de 240.00 y 200.00 por descontar lleva una prenda de 60.00 cargada a su sueldo
- **THEN** la venta se registra, su cargo de 60.00 queda pendiente y la respuesta avisa que supera el próximo pago, sin mostrar esos montos

#### Scenario: Cálculo previo sin aviso
- **WHEN** se pide el cálculo previo de esa misma venta con el medio "Descuento por planilla"
- **THEN** la respuesta trae las líneas y los totales, sin el aviso ni otra señal de que la deuda supera el próximo pago

#### Scenario: Deuda dentro del próximo pago
- **WHEN** la misma empleada lleva una prenda de 40.00
- **THEN** la venta se registra sin aviso

### Requirement: Próximo pago estimado
Para ese aviso, el próximo pago SHALL ser el sueldo del periodo, si la persona cobra sueldo fijo, o los ingresos de su último periodo regular confirmado, si cobra por día. Sin el módulo PLANILLA, o si no se puede estimar, MUST NOT haber aviso.

#### Scenario: Pago por día
- **WHEN** un empleado que cobra por día, con ingresos de 220.00 en su último periodo confirmado y sin deudas, lleva una prenda de 230.00 cargada a su sueldo
- **THEN** la venta se registra con el aviso

#### Scenario: Pago por día sin periodos confirmados
- **WHEN** un empleado que cobra por día, sin periodos confirmados, lleva una prenda de 40.00 cargada a su sueldo
- **THEN** la venta se registra sin aviso

### Requirement: Productos sin precio en una venta
Una venta detallada o su cálculo previo con un producto que no tiene precio base ni precio propio en la sede MUST rechazarse con 422 `PRODUCTO_SIN_PRECIO`, indicando el producto, aunque la línea traiga un precio escrito. MUST NOT registrarse la venta, el pago ni la salida de stock.

#### Scenario: Venta de un producto sin precio
- **WHEN** se registra la venta de una "GORRA-01" sin precio
- **THEN** el sistema responde 422 `PRODUCTO_SIN_PRECIO` y el stock no cambia

#### Scenario: Precio escrito a mano
- **WHEN** se registra esa venta con un precio unitario de 25.00
- **THEN** el sistema responde 422 `PRODUCTO_SIN_PRECIO`

#### Scenario: Precio solo en una sede
- **WHEN** "GORRA-01" no tiene precio base y tiene precio propio 28.00 en la sede "AEROPUERTO"
- **THEN** se vende a 28.00 en "AEROPUERTO" y se rechaza en las demás sedes

### Requirement: Lista de ventas
Un usuario con VENTAS:VER SHALL listar, por páginas y de la más reciente a la más antigua, las ventas detalladas de una sede a la que tiene acceso. Cada fila MUST traer el número, la hora, el cliente o el empleado que compró, cuántos productos lleva, los medios de pago con su monto, el total, el estado, si tuvo devoluciones, el canal y el número de comprobante si lo tiene. La lista SHALL filtrarse por medio de pago y por estado. MUST NOT traer el total vendido ni otros importes acumulados.

#### Scenario: Ventas de hoy
- **WHEN** el cajero de "CENTRO" lista las ventas después de registrar la 1395 por 50.00 y la 1396 por 80.00
- **THEN** recibe la 1396 y luego la 1395, cada una con su total, y ningún importe que las sume

#### Scenario: Filtro por medio de pago
- **WHEN** lista las ventas pagadas con Yape y una se pagó con 30.00 en efectivo y 20.00 por Yape
- **THEN** esa venta aparece, con sus dos pagos

#### Scenario: Ventas anuladas o devueltas
- **WHEN** lista las anuladas o devueltas
- **THEN** recibe las ventas anuladas, las devueltas por completo y las que tienen alguna devolución

#### Scenario: Otra sede
- **WHEN** un usuario asignado solo a "NORTE" pide la lista de "CENTRO"
- **THEN** el sistema responde 403 SEDE_NO_PERMITIDA

### Requirement: Fechas de la lista de ventas
Sin fechas, la lista SHALL traer las ventas de hoy, según la hora de Perú. Pedir cualquier otra fecha MUST exigir además VENTAS:REPORTE, con un rango de hasta 92 días.

#### Scenario: Cajero pide ayer
- **WHEN** un usuario con VENTAS:VER, sin VENTAS:REPORTE, lista las ventas de ayer
- **THEN** el sistema responde 403 ACCESO_DENEGADO

#### Scenario: Encargada revisa la semana
- **WHEN** un usuario con VENTAS:VER y VENTAS:REPORTE lista los últimos 7 días
- **THEN** recibe las ventas de esos días, por páginas

#### Scenario: Rango muy largo
- **WHEN** ese usuario pide 93 días
- **THEN** el sistema responde con un error de validación en las fechas

### Requirement: Venta por su número
Un usuario con VENTAS:VER SHALL encontrar una venta de una de sus sedes, de cualquier fecha, por su número o por el número de su comprobante, sin distinguir mayúsculas ni espacios. El número de una nota de crédito SHALL llevar a la venta que corrige. Si no hay ninguna, el sistema MUST responder 404, sin decir si existe en otra sede.

#### Scenario: Número de venta de otro día
- **WHEN** el cajero busca "1352", una venta de la semana pasada en su sede
- **THEN** recibe esa venta

#### Scenario: Número de comprobante
- **WHEN** busca "b001-84", la boleta de la venta 1379
- **THEN** recibe la venta 1379

#### Scenario: Venta de otra sede
- **WHEN** un usuario asignado solo a "NORTE" busca en su sede el número de una boleta de "CENTRO"
- **THEN** el sistema responde 404

### Requirement: Búsqueda de productos para vender
Un usuario con VENTAS:CREAR SHALL buscar, por páginas, los productos activos que se pueden ofrecer en una sede, por palabras del código o del nombre, por código de barras y por categoría, aunque no tenga INVENTARIO:VER. Cada producto MUST traer su código, nombre, unidad, atributos, foto principal, precio vigente en la sede y stock en el almacén de la venta. MUST NOT traer costos, margen ni movimientos. El precio y el almacén MUST ser los que usaría la venta.

#### Scenario: Precio de la sede
- **WHEN** el cajero de "NORTE" busca "martillo", con precio base 25.00 y precio 27.00 en "NORTE"
- **THEN** recibe el martillo a 27.00, con el stock de la tienda de "NORTE" y sin costo

#### Scenario: Lector de código de barras
- **WHEN** busca un texto igual al código de barras de un producto
- **THEN** recibe solo ese producto, marcado como coincidencia exacta

#### Scenario: Producto sin precio
- **WHEN** un producto activo todavía no tiene precio en la sede
- **THEN** aparece marcado como sin precio, y sin un precio 0

#### Scenario: Sin permiso para vender
- **WHEN** un usuario sin VENTAS:CREAR usa esta búsqueda
- **THEN** el sistema responde 403 PERMISO_DENEGADO

### Requirement: Modelos en la búsqueda para vender
Un modelo con variantes SHALL aparecer una sola vez, con el precio más bajo de sus variantes, su stock sumado y cuántas variantes coinciden con lo buscado. Si coinciden solo algunas y son 6 o menos, MUST traerlas listadas. Una palabra de un solo carácter MUST coincidir con una palabra completa del nombre. Al indicar un modelo, SHALL traer todas sus variantes activas con su precio y stock.

#### Scenario: Buscar el modelo
- **WHEN** el cajero busca "polo", con el modelo "Polo básico" de 12 variantes desde 39.00
- **THEN** recibe una sola tarjeta "Polo básico", desde 39.00 y con 12 variantes

#### Scenario: Buscar talla y color
- **WHEN** busca "polo m azul"
- **THEN** la tarjeta trae listada la variante azul en talla M, y no la azul en talla L

#### Scenario: Abrir la tabla de tallas
- **WHEN** pide los productos del modelo "Polo básico"
- **THEN** recibe sus 12 variantes con talla, color, precio y stock

#### Scenario: Páginas completas
- **WHEN** hay 30 tarjetas y se piden páginas de 20
- **THEN** la primera trae 20 y la segunda las otras 10, sin repetir ninguna

### Requirement: Dónde hay cuando no queda
Si un producto no tiene stock en el almacén de la venta, la búsqueda para vender SHALL decir dónde hay: las ubicaciones de ese almacén, los otros almacenes de la sede por su nombre y las demás sedes con su total. El stock MUST ser el que la venta puede sacar, sin contar lo que está en una ubicación.

#### Scenario: Queda en un estante
- **WHEN** en la tienda hay 0 sin ubicación y 5 en "Góndola A"
- **THEN** recibe stock 0 y 5 en "Góndola A"

#### Scenario: Queda en el almacén principal
- **WHEN** el cajero busca un producto con 0 en la tienda, 8 en el almacén principal de su sede y 3 en "NORTE"
- **THEN** recibe stock 0, 8 en el almacén principal y 3 en la sede "NORTE"

#### Scenario: Hay en la tienda
- **WHEN** el producto tiene 5 en la tienda
- **THEN** recibe stock 5, sin otros lugares

### Requirement: Rango del listado de reportes diarios
El listado de reportes diarios SHALL abarcar hasta 92 días. Un rango más largo, o uno cuyo fin es anterior a su inicio, MUST responder 400 en `hasta`.

#### Scenario: Listado de dos años
- **WHEN** un usuario lista los reportes diarios del 2026-01-01 al 2027-12-31
- **THEN** el sistema responde 400 en `hasta`
