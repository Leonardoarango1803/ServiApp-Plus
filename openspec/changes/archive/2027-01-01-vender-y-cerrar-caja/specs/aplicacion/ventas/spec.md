# aplicacion/ventas Specification

## Purpose
Permite atender a un cliente en la tienda de principio a fin, encontrar lo que se vendió hoy y anular una venta, desde un celular o una computadora.

## ADDED Requirements

### Requirement: Armar una venta
Quien tiene VENTAS:CREAR SHALL buscar productos por texto o categoría y agregarlos a la venta. La pantalla MUST mostrar el precio, lo que queda y, si no queda, dónde hay. Los totales y las promociones MUST ser los que calcula el backend.

#### Scenario: Producto suelto
- **WHEN** el cajero toca dos veces "Arroz 5 kg", de 24.00
- **THEN** la venta tiene una línea con cantidad 2 y total 48.00

#### Scenario: Producto con tallas
- **WHEN** toca "Polo básico" y elige talla M, color azul
- **THEN** se agrega esa variante

#### Scenario: Promoción
- **WHEN** agrega 3 jabones de 3.50 con un 3x2 vigente
- **THEN** la línea muestra la promoción y el total es 7.00

#### Scenario: Agotado
- **WHEN** un producto tiene 0 en la tienda y 8 en el almacén principal
- **THEN** la tarjeta dice dónde hay y no lo agrega

#### Scenario: Sin precio
- **WHEN** un producto todavía no tiene precio en la sede
- **THEN** la tarjeta lo dice y no lo agrega

#### Scenario: Sede que registra solo el total del día
- **WHEN** la sede está en modo REPORTE_DIARIO
- **THEN** Vender explica que las ventas se anotan al cerrar la caja y lleva a Caja

### Requirement: Lector de códigos de barras
En Vender, un código leído SHALL agregar su producto sin tocar antes el buscador.

#### Scenario: Dos lecturas seguidas
- **WHEN** el lector envía dos veces el código del aceite
- **THEN** la venta tiene 2 aceites y el buscador queda vacío

#### Scenario: Código desconocido
- **WHEN** el lector envía un código que no existe
- **THEN** la pantalla lo avisa, muestra el código y la venta no cambia

### Requirement: Cobrar
La pantalla SHALL cobrar con los medios de pago activos de la empresa, en uno o varios pagos que sumen el total. En efectivo MUST calcular el vuelto sobre lo recibido. Dejar una parte a cuenta MUST exigir un cliente. Confirmar MUST estar deshabilitado mientras falte pagar, y decir cuánto falta.

#### Scenario: Efectivo con vuelto
- **WHEN** cobra 48.00 y escribe que recibió 50.00
- **THEN** la pantalla muestra un vuelto de 2.00 y la venta registra 48.00 en efectivo

#### Scenario: Pago dividido
- **WHEN** cobra 50.00 con 30.00 en efectivo y 20.00 por Yape
- **THEN** la venta queda registrada con los dos pagos

#### Scenario: A cuenta sin cliente
- **WHEN** elige A cuenta con "Clientes varios"
- **THEN** la pantalla pide elegir un cliente antes de confirmar

#### Scenario: Cambió el precio
- **WHEN** el precio de un producto cambia mientras cobra
- **THEN** la venta no se registra, la pantalla muestra el total nuevo y pide confirmar otra vez

#### Scenario: Sin caja abierta
- **WHEN** la sede exige caja y no hay ninguna que pueda usar
- **THEN** Efectivo aparece deshabilitado con el motivo, y Yape se puede usar

### Requirement: Una venta, un solo registro
La pantalla MUST NOT registrar dos veces la misma venta si se toca dos veces Confirmar, se corta la conexión o se recarga la página.

#### Scenario: Doble toque
- **WHEN** el cajero toca Confirmar dos veces seguidas
- **THEN** se registra una sola venta

#### Scenario: Se corta al confirmar
- **WHEN** la venta se registra pero la respuesta no llega, y el cajero toca "Comprobar la venta"
- **THEN** ve el número de esa venta y no se crea otra

#### Scenario: Recarga con el cobro sin respuesta
- **WHEN** recarga la página antes de comprobar
- **THEN** la venta sigue congelada con el botón "Comprobar la venta"

#### Scenario: Recarga con una venta a medias
- **WHEN** recarga la página con tres productos agregados y sin confirmar
- **THEN** la venta conserva los tres

### Requirement: Cliente de la venta
La pantalla SHALL buscar clientes por nombre o documento. Registrar uno nuevo MUST mostrarse solo con VENTAS:CLIENTES.

#### Scenario: Cliente nuevo
- **WHEN** quien tiene VENTAS:CLIENTES registra un cliente con DNI 45678912 mientras vende
- **THEN** queda elegido en la venta, con sus productos intactos

#### Scenario: Factura sin RUC
- **WHEN** pide factura para un cliente con DNI
- **THEN** la venta no se registra y la pantalla dice, junto al cliente, que la factura necesita RUC

### Requirement: Ventas de hoy
Quien tiene VENTAS:VER SHALL ver las ventas de hoy de su sede, filtrarlas por medio de pago o estado, y abrir una por su número o el de su comprobante. Sin VENTAS:REPORTE, la pantalla MUST NOT mostrar un total acumulado.

#### Scenario: Buscar una venta antigua
- **WHEN** escribe "B001-84", de la semana pasada
- **THEN** se abre esa venta con sus productos y pagos

#### Scenario: Cajero sin reportes
- **WHEN** un cajero sin VENTAS:REPORTE abre Ventas
- **THEN** ve cada venta con su importe y ningún total del día

### Requirement: Anular una venta desde la pantalla
Anular SHALL mostrarse solo con VENTAS:ANULAR, pedir el motivo y avisar antes qué pasará con el dinero. El dinero de Yape, tarjeta u otro medio que no sea efectivo MUST señalarse como algo que se devuelve a mano.

#### Scenario: Encargada anula
- **WHEN** la encargada anula con motivo una venta de 48.00 en efectivo
- **THEN** la venta queda anulada en la lista y la caja registra la salida de 48.00

#### Scenario: Cajero sin el permiso
- **WHEN** un cajero sin VENTAS:ANULAR abre una venta
- **THEN** no ve la opción de anular

#### Scenario: Pagada con Yape
- **WHEN** se va a anular una venta pagada con 20.00 por Yape
- **THEN** la pantalla avisa que esos 20.00 se devuelven a mano
