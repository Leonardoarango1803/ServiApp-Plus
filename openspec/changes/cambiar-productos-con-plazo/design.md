# Design

## Context

La devolución ya resuelve casi todo un lado: valida cantidades, calcula lo que el cliente pagó por cada línea con sus descuentos y su cupón, regresa el stock a su costo y emite la nota de crédito. La venta resuelve el otro. Falta unirlas sin que el dinero entre y salga dos veces.

Las reglas de pantalla ya están diseñadas en `PROTOTYPE/diseno/04-ventas-y-caja/DISENO.md`. Este documento dice cómo cumplirlas.

## Goals / Non-Goals

**Goals:** un cambio en un solo paso, con la caja, el stock, la deuda y los reportes correctos, y que el cajero lo resuelva sin poder sacar dinero.

**Non-Goals:** reemplazar la devolución, que sigue igual para quien puede hacerla.

## Decisions

### D1. Un cambio son una devolución y una venta unidas

Las dos se registran en una transacción. La venta nueva guarda `cambioDeId`, la venta que se cambió, y `primeraVentaId`, la del inicio de la cadena. La devolución guarda la venta que originó.

La operación recibe una línea vendida con su cantidad, lo que se entrega, el motivo (`TALLA`, `COLOR` o `FALLA`), los pagos y la caja. Acepta clave de idempotencia y bloquea la venta original, como las dos operaciones que une.

Descartado: editar las líneas de la venta original. Perdería lo que se vendió de verdad y contradiría su comprobante.

### D2. La diferencia se calcula de dos formas

| Qué se lleva | Lo devuelto vale | Lo nuevo vale |
|---|---|---|
| Otra talla o color del mismo modelo, o el mismo producto por falla, en la misma cantidad | Lo que pagó | Lo que pagó, más la diferencia entre los precios de hoy |
| Cualquier otra cosa | Lo que pagó | El precio de hoy, con la mayor entre su promoción y el descuento de personal, si la venta lo tuvo |

Con la primera, dos tallas que hoy valen lo mismo no cobran nada, aunque se haya comprado en oferta. Nunca se devuelve más de lo que se pagó.

No se aceptan precios ni descuentos a mano, ni cupones. Lo que no se cobra de lo nuevo en la primera forma queda como descuento de la línea, con origen `CAMBIO`.

### D3. Solo se mueve la diferencia

La venta nueva lleva un pago con el medio interno `CAMBIO` por la parte cubierta con lo devuelto. No mueve la caja ni las cuentas, y nadie puede usarlo en una venta común.

- **El cliente paga más:** el resto se paga con los medios de siempre, salvo a cuenta y planilla.
- **El cliente paga menos:** la diferencia sigue las reglas de una devolución: baja primero su deuda y el resto sale en efectivo. Un pago en línea queda como reembolso pendiente.
- **Queda igual:** no se mueve nada.

La deuda de una venta a cuenta se queda en su documento original. Si después se devuelve lo que vino del cambio, se busca esa deuda en la primera venta. Sin esto saldría efectivo por algo que el cliente aún debe.

### D4. El permiso depende del dinero

Con `VENTAS:CREAR` alcanza si la diferencia es cero o la paga el cliente. Si queda a favor del cliente, se pide también `VENTAS:ANULAR`, incluso si solo baja su deuda. Sin él responde 403 `ACCESO_DENEGADO`. El cálculo previo lo indica con `requiereAutorizacion`, sin fallar.

### D5. Las dos reglas

`PLAZO_CAMBIO_DIAS` es un entero de 0 a 365. Se cuentan días calendario de Lima desde la primera venta: con 7, algo comprado el 10 se cambia hasta el 17, y con 0, solo el mismo día. Pasado el plazo, 422 `CAMBIO_FUERA_DE_PLAZO`, con la fecha límite.

`CATEGORIAS_SIN_CAMBIO` es una lista de categorías del catálogo e incluye sus subcategorías. Se mira la categoría de lo que se devuelve: 422 `CATEGORIA_SIN_CAMBIO`.

Las dos valen para todos, también para quien dirige la sede. Para una excepción está la devolución.

Descartado: una marca en cada producto. La decisión fue por categorías.

### D6. Qué no se cambia

- Lo cargado al sueldo, porque el cargo es de toda la venta.
- Lo que se vende por peso, volumen o largo, según la unidad del producto (kilo, litro o metro).
- Lo de una venta anulada o ya devuelta.

Responde 422 `CAMBIO_NO_PERMITIDO` con el motivo. El cambio se hace en la sede de la venta.

### D7. Lo que vuelve con falla no se vende

Con motivo `FALLA`, la unidad entra por la devolución y sale en la misma operación con motivo `MERMA`. El stock para vender no sube, y la pérdida queda en el kárdex con su costo. Solo en este caso se puede entregar el mismo producto.

Descartado: un almacén de productos con falla. Obligaría a cada empresa a crearlo.

### D8. No cuenta como otra venta

La venta de un cambio no suma en el número de ventas, el ticket promedio, las ventas por hora ni el uso del plan. En los totales, la venta nueva suma y la devolución resta, así que el día cambia solo por la diferencia. En el total por medio de pago, `CAMBIO` se compensa y no aparece.

En los reportes por producto sí se ven los dos lados, porque un producto volvió y otro salió. El reporte de ventas muestra de qué venta viene cada cambio.

### D9. Comprobantes, por confirmar con el contador

La propuesta usa lo que ya existe: nota de crédito por devolución de lo que vuelve y un comprobante nuevo, del mismo tipo que el original, por el total de lo entregado. Se emiten aunque no haya diferencia. Si la venta no tenía comprobante, el cambio tampoco lo lleva.

Descartado por ahora: no emitir nada si la diferencia es cero. El comprobante del cliente diría un producto que ya no tiene.

Si el contador indica otra cosa, solo cambian esta decisión y su requisito.

### D10. Una venta con cambios no se anula

Ni la original ni la nueva: 409 `VENTA_CON_CAMBIOS`. Anular una dejaría la otra sin sustento. Se puede devolver lo que queda.

## Risks / Trade-offs

- [El contador pide otro comprobante] → Se confirma antes de programar. El resto no depende de eso.
- [Un cajero hace cambios falsos para llevarse productos] → Todo cambio deja la devolución, la venta y la auditoría `VENTAS.PRODUCTO_CAMBIADO` con su nombre. La falla se puede revisar como merma.
- [El precio de hoy subió y el cliente reclama la diferencia por otra talla] → Todas las tallas suben juntas en general, y entonces la diferencia es cero.
- [Se cambia el plazo con compras hechas] → Rige el plazo vigente al momento del cambio.

## Migration Plan

Las migraciones agregan columnas que pueden quedar vacías, las dos reglas y el medio `CAMBIO`. Las ventas y devoluciones anteriores no cambian. Las vistas de reportes se vuelven a crear con las mismas columnas en el mismo orden, más la nueva al final. Los números de migración se toman al programar.
