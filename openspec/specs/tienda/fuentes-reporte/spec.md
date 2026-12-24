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
