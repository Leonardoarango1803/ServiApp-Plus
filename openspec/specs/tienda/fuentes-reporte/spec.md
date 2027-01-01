# tienda/fuentes-reporte Specification

## Purpose

Pone a disposición de los reportes personalizados los datos de ventas, inventario, compras, caja, gastos y cobranzas como fuentes de solo lectura, con sus campos descritos. Así la tienda arma sus reportes sin acceder a las tablas internas ni ver datos que su rol no permite.

## Requirements

### Requirement: Catálogo de fuentes
Un usuario con REPORTES:VER SHALL consultar las fuentes disponibles. De cada una se muestra el código, el nombre, el grupo, el campo de fecha principal y sus campos. De cada campo, el código, la etiqueta, el tipo (`TEXTO`, `ENTERO`, `DECIMAL`, `DINERO`, `FECHA`, `BOOLEANO`) y, si es una lista cerrada, sus valores posibles.

#### Scenario: Campos de las líneas vendidas
- **WHEN** un usuario con REPORTES:VER y VENTAS:VER consulta las fuentes
- **THEN** ve la fuente `VENTAS_LINEAS`, con fecha principal `fecha`, el campo `ventaNeta` de tipo `DINERO` y el campo `origenDescuento` con los valores `PROMOCION`, `PERSONAL`, `MANUAL` y `NINGUNO`

### Requirement: Acceso a una fuente
Una fuente SHALL estar disponible solo si el módulo que la publica está activo para la empresa y el usuario tiene el permiso de ver de ese módulo. Las fuentes que no cumplen MUST NOT aparecer en el catálogo, y usarlas en un reporte MUST responder 403.

#### Scenario: Usuario sin permiso de compras
- **WHEN** un usuario con REPORTES:VER, VENTAS:VER e INVENTARIO:VER, sin COMPRAS:VER, consulta las fuentes
- **THEN** ve las fuentes de ventas y de inventario y no ve `COMPRAS_LINEAS` ni `CUENTAS_POR_PAGAR`

#### Scenario: Módulo inactivo
- **WHEN** la empresa desactiva COMPRAS y un administrador ejecuta un reporte sobre `COMPRAS_LINEAS`
- **THEN** el sistema responde 403 y la fuente no aparece en el catálogo

### Requirement: Datos de solo lectura de la propia empresa
Las fuentes SHALL mostrar solo datos de la empresa del usuario y MUST NOT permitir modificar datos. Las fechas y horas SHALL expresarse en la hora de Lima.

#### Scenario: Dos empresas
- **WHEN** la empresa A y la empresa B tienen ventas y un usuario de A ejecuta un reporte de `VENTAS_LINEAS`
- **THEN** el reporte solo muestra las ventas de A

#### Scenario: Venta cerca de medianoche
- **WHEN** una venta se registra el 2027-07-20 a las 23:30 hora de Lima
- **THEN** su campo `fecha` en las fuentes de ventas es 2027-07-20

### Requirement: Fuente de líneas vendidas
`VENTAS_LINEAS` (VENTAS:VER) SHALL tener una fila por línea de venta detallada no anulada. Campos: fecha, hora, sede, número, cliente, producto, categoría, unidad, cantidad, precio unitario, venta bruta, descuento, origen del descuento, promoción, cupón, cupón prorrateado, venta neta, costo y margen. El costo y el reparto del cupón MUST coincidir con la rentabilidad de simuladores.

#### Scenario: Polo con promoción y cupón
- **WHEN** se vendieron 10 polos de 40.00 con 60.00 de descuento de línea, 20.00 de cupón prorrateado y costo de salida 22.00
- **THEN** la suma de las líneas del polo da venta bruta 400.00, venta neta 320.00, costo 220.00 y margen 100.00, igual que la rentabilidad del mismo rango

#### Scenario: Venta anulada
- **WHEN** se anula una venta detallada
- **THEN** sus líneas dejan de aparecer en `VENTAS_LINEAS`

### Requirement: Fuentes de ventas y pagos
`VENTAS` (VENTAS:VER) SHALL tener una fila por venta detallada, anulada o no, con su estado, cliente, subtotal, descuento, cupón y total. `VENTAS_PAGOS` (VENTAS:VER) SHALL tener una fila por medio de pago de cada venta detallada no anulada y de cada reporte diario, con el origen `DETALLADA` o `REPORTE_DIARIO`.

#### Scenario: Ventas del día por medio de pago
- **WHEN** una sede registra una venta detallada de 50.00 en Yape y otra sede declara un reporte diario con 300.00 en efectivo y 120.00 en Yape
- **THEN** `VENTAS_PAGOS` del día agrupado por medio da Yape 170.00 y efectivo 300.00

### Requirement: Fuentes de inventario
`STOCK` (INVENTARIO:VER) SHALL tener una fila por producto, almacén y ubicación con stock, con su cantidad, costo promedio, valor al costo, precio y valor al precio. `KARDEX` (INVENTARIO:VER) SHALL tener una fila por registro del kárdex con fecha, tipo y motivo del movimiento, documento, producto, almacén, ubicación, entrada, salida, costo unitario, importe y saldo.

#### Scenario: Stock valorizado
- **WHEN** el almacén principal tiene 20 polos con costo promedio 22.00 y precio 40.00
- **THEN** `STOCK` muestra valor al costo 440.00 y valor al precio 800.00

#### Scenario: Salida en el kárdex
- **WHEN** una venta saca 5 polos con costo 22.00
- **THEN** `KARDEX` muestra una fila con salida 5, entrada 0 e importe 110.00

### Requirement: Fuentes de compras
`COMPRAS_LINEAS` (COMPRAS:VER) SHALL tener una fila por línea de compra no anulada, con fecha, sede, proveedor, comprobante, estado, producto o descripción, categoría, cantidad, costo unitario e importe. `CUENTAS_POR_PAGAR` (COMPRAS:VER) SHALL tener una fila por documento por pagar, con proveedor, emisión, vencimiento, monto, saldo, estado y días de atraso.

#### Scenario: Deuda vencida
- **WHEN** hoy es 2027-07-20 y un documento de 500.00 con saldo 200.00 venció el 2027-07-10
- **THEN** `CUENTAS_POR_PAGAR` lo muestra con saldo 200.00 y 10 días de atraso

### Requirement: Fuentes de caja
`CAJA_MOVIMIENTOS` (CAJA:VER) SHALL tener una fila por movimiento de caja, con fecha, hora, sede, caja, tipo, origen, categoría, naturaleza, medio, si es efectivo, monto, si es una reversión y motivo. `CIERRES_CAJA` (CAJA:VER) SHALL tener una fila por sesión de caja, con fecha, sede, caja, estado, fondo inicial, esperado, contado, diferencia, guardado y lo que queda.

#### Scenario: Egresos por naturaleza
- **WHEN** en el mes hubo egresos de caja de naturaleza GASTO por 150.00 y de COMPRA_MERCADERIA por 400.00
- **THEN** `CAJA_MOVIMIENTOS` del mes, filtrado por tipo egreso y agrupado por naturaleza, da GASTO 150.00 y COMPRA_MERCADERIA 400.00

### Requirement: Fuentes de gastos y cobranzas
`GASTOS` (FINANZAS:VER) SHALL tener una fila por obligación de gasto fijo, con gasto, categoría, sede, período, vencimiento, monto, pagado, saldo y estado (`PENDIENTE`, `PAGADA`, `VENCIDA` u `OMITIDA`). `CUENTAS_POR_COBRAR` (VENTAS:VER) SHALL tener una fila por cuenta, con cliente, venta, sede, emisión, vencimiento, monto, saldo, estado y días de atraso. `COBROS` (VENTAS:VER) SHALL tener una fila por cobro, con cliente, fecha, sede, medio, monto y estado.

#### Scenario: Gasto vencido
- **WHEN** hoy es 2027-07-20 y la luz de junio, de 180.00, venció el 2027-07-15 sin pagos
- **THEN** `GASTOS` la muestra con saldo 180.00 y estado `VENCIDA`

### Requirement: Canal y campaña en las fuentes de ventas
Las fuentes `VENTAS_LINEAS` y `VENTAS` SHALL incluir el canal de la venta. `VENTAS_LINEAS` SHALL incluir la campaña de la promoción o del cupón aplicado, si la hay. Ambos campos MUST poder usarse para filtrar y agrupar.

#### Scenario: Ventas de la campaña por canal
- **WHEN** se agrupa `VENTAS_LINEAS` por canal con el filtro de la campaña "DIA-MADRE-2027"
- **THEN** el reporte muestra la venta neta de la campaña por canal

### Requirement: Fuentes limitadas a las sedes del usuario
La ejecución, la vista previa y la descarga de un reporte SHALL traer solo las filas de las sedes a las que el usuario tiene acceso. Los subtotales, totales, conteo de filas y gráfico MUST calcularse sobre esas filas. La sede de una fila SHALL ser la que muestra su campo `sede`; en `KARDEX`, la del almacén. Un usuario con acceso a todas las sedes o un acceso de soporte SHALL ver todas las filas.

#### Scenario: Ventas de mi sede
- **WHEN** un usuario con acceso solo a "NORTE", con REPORTES:VER y VENTAS:VER, ejecuta un reporte de `VENTAS_LINEAS` agrupado por sede, con ventas en "CENTRO" y en "NORTE"
- **THEN** el resultado solo tiene el grupo de "NORTE" y el total es la venta de "NORTE"

#### Scenario: Acceso a todas las sedes
- **WHEN** el administrador, con CONFIGURACION:TODAS_LAS_SEDES, ejecuta el mismo reporte
- **THEN** el resultado tiene los grupos de "CENTRO" y "NORTE" y el total de la empresa

#### Scenario: Kárdex por el almacén
- **WHEN** el usuario de "NORTE" previsualiza un diseño de `KARDEX`, con ingresos en un almacén de "CENTRO" y en uno de "NORTE"
- **THEN** solo ve las filas del almacén de "NORTE"

#### Scenario: Descarga de mi sede
- **WHEN** el usuario de "NORTE" descarga en CSV un reporte de `STOCK` sin agrupar, con total en la cantidad
- **THEN** el archivo solo tiene las filas de los almacenes de "NORTE" y la fila "Total" suma solo esas filas

### Requirement: Filtro por una sede ajena
Un filtro del reporte o un filtro adicional sobre el campo `sede` SHALL sumarse al límite de sedes del usuario y MUST NOT ampliarlo. Si el filtro solo deja filas de sedes sin acceso, el reporte SHALL salir sin filas, sin responder 403: los reportes no reciben `sedeId` y el campo `sede` es un texto de la fuente.

#### Scenario: Reporte guardado de otra sede
- **WHEN** el usuario de "NORTE" ejecuta un reporte de `VENTAS` guardado por el administrador con el filtro sede `IGUAL` al nombre de "CENTRO"
- **THEN** recibe 200 con cero filas

#### Scenario: Filtro que excluye mi sede
- **WHEN** ese usuario ejecuta un reporte de `VENTAS` con el filtro adicional sede `DISTINTO` del nombre de "NORTE"
- **THEN** recibe 200 con cero filas y no ve las ventas de "CENTRO"

### Requirement: Registros de toda la empresa en las fuentes
Las filas sin sede de una fuente, como los gastos fijos de toda la empresa en `GASTOS`, SHALL ser visibles para todo usuario que pueda usar la fuente, igual que en las demás consultas por sede. Este requisito es un supuesto que confirma el dueño.

#### Scenario: Gasto de toda la empresa
- **WHEN** existen el gasto "Contador" sin sede y el gasto "Luz Centro" de "CENTRO", y el usuario de "NORTE", con FINANZAS:VER, ejecuta un reporte de `GASTOS`
- **THEN** ve las obligaciones de "Contador" y no las de "Luz Centro"

### Requirement: Sede declarada en cada fuente
Cada fuente publicada SHALL declarar la columna de sede de su vista o declararse de toda la empresa. Una fuente de toda la empresa SHALL mostrar todas sus filas a quien la pueda usar, como en el requisito anterior. Una columna de sede que no es un identificador simple MUST impedir que la aplicación arranque. La columna de sede MUST NOT aparecer como campo de la fuente.

#### Scenario: Fuentes actuales
- **WHEN** se revisan las fuentes publicadas por ventas, inventario, compras, caja y finanzas
- **THEN** todas declaran su columna de sede y ninguna es de toda la empresa

#### Scenario: Columna de sede no válida
- **WHEN** un módulo declara una fuente con la columna de sede `sede_id; drop table venta`
- **THEN** la verificación de fuentes al arrancar la rechaza

#### Scenario: Catálogo sin la columna de sede
- **WHEN** un usuario consulta el catálogo de fuentes
- **THEN** ninguna fuente muestra un campo con la columna de sede, y un reporte que usa `sedeId` como campo responde con un error de validación

### Requirement: Campos de costo
Los campos que muestran o permiten calcular un costo o una ganancia SHALL estar disponibles solo con `INVENTARIO:COSTOS`, además del permiso de la fuente:
- `VENTAS_LINEAS`: costo y margen;
- `STOCK`: costo promedio y valor al costo;
- `KARDEX`: costo unitario, importe y costo promedio.

Sin ese permiso MUST NOT aparecer en el catálogo de fuentes. Las fuentes de compras siguen solo con COMPRAS:VER.

#### Scenario: Catálogo de la encargada
- **WHEN** una usuaria con REPORTES:VER, VENTAS:VER e INVENTARIO:VER, sin INVENTARIO:COSTOS, consulta las fuentes
- **THEN** `VENTAS_LINEAS` no muestra `costo` ni `margen`, `STOCK` no muestra `costoPromedio` ni `valorCosto`, y las dos conservan sus demás campos

#### Scenario: Catálogo de la contadora
- **WHEN** la contadora, con VENTAS:VER e INVENTARIO:COSTOS, consulta las fuentes
- **THEN** `VENTAS_LINEAS` muestra `costo` y `margen`

#### Scenario: Plan sin reportes
- **WHEN** una empresa con el plan Básico revisa los permisos que puede dar a un rol
- **THEN** `INVENTARIO:COSTOS` está entre ellos

### Requirement: Líneas vendidas sin costo
En `VENTAS_LINEAS`, una línea cuyo producto salió del inventario con costo 0, o sin movimiento, SHALL tener vacíos el costo y el margen. La fuente MUST traer el campo `ventaSinCosto`, con la venta neta de esas líneas y 0 en las demás. En una devolución se aplica lo mismo con el costo de su ingreso, y los montos son negativos. Para las mismas ventas sin devoluciones, la suma del margen MUST coincidir con la rentabilidad.

#### Scenario: Un producto sin costo
- **WHEN** se vendieron 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo, y un reporte suma venta neta, costo, margen y venta sin costo
- **THEN** los totales son 450.00, 220.00, 180.00 y 50.00

#### Scenario: Grupo sin ningún costo
- **WHEN** ese reporte se agrupa por producto y se ordena por margen descendente
- **THEN** los polos salen primero con 180.00, y las bolsas al final con el margen vacío y 50.00 de venta sin costo

#### Scenario: Porcentaje sobre la venta con costo
- **WHEN** un reporte agrupado por sede suma esos campos y calcula `margen / (ventaNeta - ventaSinCosto) * 100`
- **THEN** la sede muestra 45.00

#### Scenario: Devolución de un producto sin costo
- **WHEN** se devuelven 2 de esas bolsas
- **THEN** la fila de la devolución tiene vacíos el costo y el margen, y −10.00 de venta sin costo
