# tienda/promociones Specification

## Purpose

Define las promociones con vigencia y los cupones con código de la tienda, decide cuál se aplica en cada línea de la venta detallada y cuenta cuánto descuento dio cada una, para que todos los cajeros apliquen lo mismo y el dueño sepa cuánto le costó cada campaña.

## Requirements

### Requirement: Promociones con vigencia
Un usuario con PRECIOS:PROMOCIONES SHALL crear promociones de tipo DESCUENTO, NXM o PRECIO_CANTIDAD con:
- nombre;
- productos o categorías (una categoría incluye sus subcategorías);
- fecha de inicio y de fin, ambas incluidas;
- días de la semana opcionales;
- sedes opcionales (sin sedes, rige en todas).

Una promoción SHALL regir en una venta si está ACTIVA, la fecha de la venta (hora de Lima) está en su vigencia, el día está entre sus días de la semana y la sede está entre sus sedes.

#### Scenario: Fiestas Patrias en polos
- **WHEN** la promoción "Fiestas Patrias" da 15 % en la categoría "Polos" del 25 al 29 de julio y el 27 de julio se venden 2 polos de 40.00
- **THEN** la línea tiene un descuento de 12.00 y suma 68.00

#### Scenario: Fuera de vigencia
- **WHEN** el 30 de julio se venden los mismos 2 polos
- **THEN** la línea no tiene promoción y suma 80.00

#### Scenario: Solo los martes
- **WHEN** la promoción "Martes ferretero" da 10 % en "Ferretería" solo los martes y un miércoles se vende un martillo
- **THEN** la línea no tiene promoción

#### Scenario: Sede no incluida
- **WHEN** una promoción rige solo en la sede "Centro" y la venta es en la sede "Norte"
- **THEN** la línea no tiene promoción

### Requirement: Promoción de descuento
Una promoción DESCUENTO SHALL dar un porcentaje (mayor que 0 y hasta 100) sobre el importe de la línea o un monto fijo por unidad (mayor que 0). El descuento por monto MUST NOT superar el importe de la línea.

#### Scenario: Monto por unidad
- **WHEN** una promoción da 2.00 por unidad en el aceite de 12.50 y se venden 3
- **THEN** la línea tiene un descuento de 6.00

#### Scenario: Porcentaje fuera de rango
- **WHEN** se crea una promoción DESCUENTO con 120 %
- **THEN** el sistema rechaza la promoción con un error de validación en el porcentaje

### Requirement: Promoción NxM
En una promoción NXM (lleva N y paga M, con N > M ≥ 1), cada N unidades de un mismo producto en la venta SHALL pagar M. El descuento de la línea MUST ser (N − M) × precio unitario por cada grupo completo de N. Las unidades que no completan un grupo pagan el precio normal.

#### Scenario: 3x2 en jabón
- **WHEN** rige un 3x2 en el jabón de 4.50 y se venden 7 unidades
- **THEN** la línea tiene un descuento de 9.00 (dos grupos) y suma 22.50

#### Scenario: Sin grupo completo
- **WHEN** se venden 2 jabones con el mismo 3x2
- **THEN** la línea no tiene descuento por esa promoción

### Requirement: Precio por cantidad
Una promoción PRECIO_CANTIDAD SHALL tener escalas "desde X unidades, precio P por unidad", con cantidades crecientes y precios decrecientes. La línea SHALL tomar el precio de la escala más alta que alcanza su cantidad, y el descuento MUST ser (precio base − precio de la escala) × cantidad. Si la cantidad no llega a la primera escala, o el precio de la escala no es menor que el precio base, la promoción no se aplica.

#### Scenario: Gaseosa por docena
- **WHEN** la gaseosa cuesta 3.50 y rige "desde 6 a 3.00, desde 12 a 2.80" y se venden 12
- **THEN** la línea tiene un descuento de 8.40 y suma 33.60

#### Scenario: Debajo de la primera escala
- **WHEN** se venden 5 gaseosas con la misma promoción
- **THEN** la línea suma 17.50 sin descuento

### Requirement: Edición de promociones
Una promoción MAY pausarse y reanudarse. Una promoción sin usos MAY editarse por completo. Una promoción con usos MUST NOT cambiar su tipo, su regla ni sus productos o categorías (409 `PROMOCION_CON_USOS`); solo MAY pausarse, cambiar su nombre o adelantar su fecha de fin.

#### Scenario: Cambiar una promoción usada
- **WHEN** se intenta cambiar de 15 % a 20 % una promoción que ya se aplicó en ventas
- **THEN** el sistema rechaza el cambio con 409 `PROMOCION_CON_USOS`

#### Scenario: Terminar antes
- **WHEN** se adelanta al 28 de julio el fin de "Fiestas Patrias", que ya tiene usos
- **THEN** la promoción queda vigente hasta el 28 de julio

### Requirement: Mejor promoción por línea
Con el módulo PRECIOS activo, cada línea de una venta detallada SHALL recibir la promoción vigente que le dé el mayor descuento, sin acumular promociones en una línea. Ante un empate, gana la que termina antes y luego la más antigua. La línea MUST guardar el precio base como precio unitario, el descuento de la promoción y la promoción aplicada. Los descuentos se redondean a dos decimales por línea.

#### Scenario: Gana el mayor descuento
- **WHEN** el jabón de 4.50 tiene un 3x2 y además su categoría tiene 10 %, y se venden 3
- **THEN** la línea recibe el 3x2 con descuento 4.50

#### Scenario: El otro descuento es mayor
- **WHEN** con las mismas promociones se venden 2 jabones
- **THEN** la línea recibe el 10 % con descuento 0.90

### Requirement: Líneas sin promoción
Una línea con descuento manual, o con un precio unitario distinto del precio base, MUST NOT recibir promociones. Con el módulo PRECIOS inactivo, ninguna venta MUST aplicar promociones.

#### Scenario: Descuento manual
- **WHEN** el cajero pone a mano un descuento de 1.00 en una línea de polos durante "Fiestas Patrias"
- **THEN** la línea tiene descuento 1.00 y ninguna promoción

#### Scenario: Módulo inactivo
- **WHEN** el módulo PRECIOS está inactivo y rige "Fiestas Patrias"
- **THEN** la venta no aplica promociones y se calcula como antes

### Requirement: Cupones con código
Un usuario con PRECIOS:PROMOCIONES SHALL crear cupones con:
- código único en la empresa, sin distinguir mayúsculas;
- descuento PORCENTAJE (con tope opcional) o MONTO;
- vigencia de fechas;
- monto mínimo de compra opcional;
- límite de usos total opcional;
- si se acumula con promociones.

Un cupón con usos MUST NOT cambiar su código ni su descuento; MAY desactivarse o adelantar su fin.

#### Scenario: Código repetido
- **WHEN** se crea el cupón "verano" y ya existe "VERANO"
- **THEN** el sistema rechaza el cupón con un error de conflicto

#### Scenario: Cambiar un cupón usado
- **WHEN** se intenta cambiar de 10 % a 15 % un cupón que ya se usó
- **THEN** el sistema rechaza el cambio con un error de conflicto

### Requirement: Aplicación del cupón
Una venta detallada MAY llevar un solo cupón, que se aplica sobre el importe después de los descuentos de línea:
- Si el cupón es acumulable, la base es toda la venta.
- Si no lo es, la base son solo las líneas sin promoción.
- El monto mínimo se compara con el importe de toda la venta.
- El descuento MUST NOT superar el tope ni la base.

#### Scenario: Cupón de bienvenida
- **WHEN** el cupón "BIENVENIDO10" da 10 % con tope 20.00 y mínimo 50.00, y se usa como "bienvenido10" en una venta de 80.00 después de promociones
- **THEN** el cupón descuenta 8.00 y la venta suma 72.00

#### Scenario: Tope del cupón
- **WHEN** el mismo cupón se usa en una venta de 300.00
- **THEN** el cupón descuenta 20.00 y la venta suma 280.00

#### Scenario: No acumulable
- **WHEN** el cupón "SOLO5" da 5.00, no es acumulable, y la venta tiene una línea con promoción de 30.00 y otra sin promoción de 20.00
- **THEN** el cupón descuenta 5.00 sobre la línea de 20.00

### Requirement: Cupón no válido y límite de usos
Un cupón no válido MUST rechazar la venta con 422 `CUPON_NO_VALIDO` y uno de estos motivos: `NO_EXISTE`, `INACTIVO`, `NO_VIGENTE`, `VENCIDO`, `MONTO_MINIMO` (con lo que falta), `AGOTADO` o `SIN_LINEAS_APLICABLES`. Los usos que cuentan son los de ventas no anuladas. Dos ventas simultáneas MUST NOT pasar el límite.

#### Scenario: Monto mínimo
- **WHEN** "BIENVENIDO10", con mínimo 50.00, se usa en una venta de 40.00
- **THEN** el sistema rechaza la venta con `CUPON_NO_VALIDO`, motivo `MONTO_MINIMO` y falta 10.00

#### Scenario: Todo con promoción
- **WHEN** se usa "SOLO5", no acumulable, y todas las líneas tienen promoción
- **THEN** el sistema rechaza la venta con `CUPON_NO_VALIDO` y motivo `SIN_LINEAS_APLICABLES`

#### Scenario: Cupón agotado
- **WHEN** un cupón con límite de 100 usos ya está en 100 ventas no anuladas
- **THEN** el sistema rechaza la venta con `CUPON_NO_VALIDO` y motivo `AGOTADO`

#### Scenario: Último uso a la vez
- **WHEN** a un cupón le queda un uso y dos cajeros confirman ventas con él al mismo tiempo
- **THEN** una venta se confirma con el cupón y la otra se rechaza con motivo `AGOTADO`

### Requirement: Reporte de promociones
Un usuario con PRECIOS:VER SHALL consultar, para un rango de fechas y sede opcional, por cada promoción la cantidad de líneas, unidades y descuento otorgado, y por cada cupón la cantidad de usos y descuento otorgado, contando solo ventas no anuladas.

#### Scenario: Balance de Fiestas Patrias
- **WHEN** del 25 al 29 de julio "Fiestas Patrias" se aplicó en 40 líneas con 65 polos y 390.00 de descuento, y una de esas ventas se anuló
- **THEN** el reporte muestra la promoción sin las líneas, unidades ni descuento de la venta anulada

### Requirement: Acceso a promociones
Consultar promociones, cupones y el reporte SHALL requerir PRECIOS:VER. Crear, editar, pausar y desactivar promociones y cupones, PRECIOS:PROMOCIONES. Aplicar promociones y cupones en una venta MUST requerir solo el permiso de crear ventas. Con el módulo PRECIOS inactivo, las rutas de promociones y cupones MUST rechazarse con acceso denegado.

#### Scenario: Cajero que crea un cupón
- **WHEN** un usuario sin PRECIOS:PROMOCIONES intenta crear un cupón
- **THEN** el sistema rechaza la solicitud con acceso denegado

### Requirement: Promoción por modelo
Una promoción SHALL poder incluir modelos además de productos y categorías. Un modelo incluido MUST abarcar todas sus variantes, incluidas las que se generen después de crear la promoción. El simulador de promociones MUST aceptar el mismo alcance.

#### Scenario: Todas las tallas en oferta
- **WHEN** la promoción "Fin de temporada" da 20 % al modelo "Polo básico" y después se genera la talla XL
- **THEN** la venta de un "Polo básico XL Negro" durante la vigencia lleva el 20 %

### Requirement: Promociones y cupones por canal
Una promoción o un cupón SHALL poder limitarse a uno o más canales: `MOSTRADOR`, `WHATSAPP` o `WEB`. Sin canales, rige en todos. Una promoción o un cupón MUST regir solo si el canal de la venta, del pedido o del cálculo está entre sus canales. El cálculo de la tienda web MUST usar el canal elegido o, si aún no se eligió, el primero habilitado en la tienda.

#### Scenario: Oferta solo por WhatsApp
- **WHEN** la promoción "Martes WhatsApp" da 20 % en "Polos" solo en el canal `WHATSAPP` y un cliente compra un polo en el mostrador
- **THEN** la línea no tiene esa promoción

#### Scenario: Cupón solo web
- **WHEN** el cupón "WEB10" rige solo en `WEB` y se usa en un pedido por WhatsApp
- **THEN** el cupón no aplica, con el motivo `CANAL`

### Requirement: Promoción de precio de oferta
Una promoción `PRECIO_OFERTA` SHALL fijar un precio por unidad mayor que 0. Si ese precio no es menor que el precio base, la promoción no se aplica. El descuento MUST ser (precio base − precio de oferta) × cantidad. Compite con las demás promociones por el mayor descuento.

#### Scenario: Polo a 29.90
- **WHEN** rige un precio de oferta de 29.90 en el polo de 40.00 y se venden 2
- **THEN** la línea tiene un descuento de 20.20 y suma 59.80

### Requirement: Horario de una promoción
Una promoción SHALL poder tener un horario, con hora de inicio y de fin en hora de Lima, dentro de cada día de su vigencia. Fuera del horario MUST NOT regir. La hora de fin MUST ser mayor que la de inicio.

#### Scenario: Oferta de mediodía
- **WHEN** una promoción rige de 12:00 a 14:00 y la venta es a las 14:05
- **THEN** la línea no tiene esa promoción

### Requirement: Cupo de unidades de una oferta
Una promoción SHALL poder tener un cupo total de unidades. Las unidades con la promoción se descuentan del cupo:
- al registrar la venta;
- al registrar un pedido web, que guarda su precio de oferta.

El cupo se libera si la venta se anula o si el pedido se cancela, vence o expira. Cuando el cupo se agota, la promoción MUST dejar de aplicarse. Si una línea pide más unidades que el cupo restante, solo las del cupo reciben la promoción.

#### Scenario: Cupo que se agota
- **WHEN** una oferta relámpago tiene cupo de 50 polos, quedan 2 y un pedido web lleva 3 polos
- **THEN** 2 polos llevan el precio de oferta y 1 el precio normal, y el cupo queda en 0

#### Scenario: Pedido cancelado
- **WHEN** se cancela un pedido que consumió 3 unidades del cupo
- **THEN** el cupo restante sube en 3

### Requirement: Máximo por pedido en una oferta
Una promoción SHALL poder limitar las unidades con la promoción por venta o pedido. Las unidades por encima del máximo MUST cobrarse al precio normal.

#### Scenario: Máximo de 2 por cliente
- **WHEN** una oferta tiene máximo 2 por pedido y un pedido lleva 5 unidades
- **THEN** 2 unidades llevan la oferta y 3 el precio normal

### Requirement: Promociones de otra sede y de toda la empresa
Un usuario SHALL ver las promociones sin sede y las que incluyen alguna de sus sedes; las demás MUST responder 404. Crear, editar, pausar o reanudar una promoción SHALL exigir acceso a todas sus sedes, las actuales y las nuevas, y una promoción sin sede SHALL exigir acceso a todas las sedes de la empresa. Sin ese acceso MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada.

#### Scenario: Promoción para todas las tiendas
- **WHEN** un usuario de NORTE crea una promoción sin indicar sede
- **THEN** recibe 403, y puede crearla si indica NORTE

#### Scenario: Pausar la promoción de otra tienda
- **WHEN** un usuario de NORTE pausa una promoción de CENTRO
- **THEN** recibe 403 y la promoción sigue activa
