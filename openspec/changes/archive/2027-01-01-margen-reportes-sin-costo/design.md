# Design

## Context

La vista `rpt_ventas_lineas` (última versión en `V1_59__rpt_ventas_sede.sql`) reparte el costo de cada salida entre las líneas del producto y pone 0 si falta. El margen es la venta neta menos ese costo. Las filas de devolución hacen lo mismo con el costo del ingreso, en negativo.

`ComparativoSedes` toma las ventas confirmadas del rango y resta al total de cada una el costo de todo su movimiento (`InventarioResumen.costoMovimientos`). Con el costo por venta completa no se sabe qué producto no lo tiene. El total de una venta de pedido web incluye el cargo de envío.

El motor de reportes ya trata bien los vacíos: `SUMA` y `PROMEDIO` los saltan, un grupo con todo vacío da vacío, y el orden los deja al final.

Todo esto se vio leyendo el código. Falta reproducirlo con pruebas.

## Goals / Non-Goals

**Goals:** que rentabilidad, `VENTAS_LINEAS` y comparativo den la misma ganancia para las mismas ventas, y que se vea cuánto quedó sin costo.

**Non-Goals:** adivinar costos o cambiar cómo se tratan las devoluciones.

## Decisions

### D1. La misma regla de `margen-ventas-sin-costo`

Una línea no tiene costo si su salida del inventario costó 0 o no existe. El margen suma solo lo que tiene costo. Si nada lo tiene, queda vacío; si no hubo ventas, es 0. Una devolución usa el costo de su ingreso, que vuelve con el costo de la venta: lo que salió sin costo vuelve sin costo.

Ejemplo con 10 polos de 40.00 y costo 22.00, y 10 bolsas de 5.00 sin costo: el margen pasa de 230.00 a 180.00, y la venta sin costo es 50.00.

### D2. La vista deja vacíos el costo y el margen

Una migración nueva copia la definición vigente y cambia el 0 por vacío. Así la corrección llega a filas, subtotales, totales, gráficos y descargas sin tocar el motor.

Descartado: que el motor reste las líneas sin costo al sumar. Es genérico y no conoce el significado de una columna.

### D3. Campo `ventaSinCosto`

Vale la venta neta de la línea si no tiene costo, y 0 si lo tiene. En una devolución es negativo. Sumado, dice cuánta venta quedó fuera del margen.

El porcentaje de ganancia sobre la venta se calcula con `margen / (ventaNeta - ventaSinCosto) * 100`. Los reportes guardados con `margen / ventaNeta` siguen funcionando, pero si hay ventas sin costo dan un porcentaje más bajo que el real. Se documenta con la fórmula nueva. No se cambian solos, porque el diseño es de quien lo guardó.

Se pone 0, y no vacío, en las líneas con costo para que esa resta no quede vacía.

### D4. El comparativo suma por producto de cada venta

Toma las líneas del rango con `lineasVendidas`, que ya reparte el cupón, y el costo de cada producto con `InventarioApi.costosDeSalida`. Junta las líneas del mismo producto en una venta y les resta su costo, así que no hace falta repartirlo. El cargo de envío no es una línea y queda fuera del margen; las ventas de la sede lo siguen incluyendo.

Se conserva el filtro por ventas confirmadas: una venta devuelta por completo sigue sin contar en el margen.

`costosDeSalida` consulta de 1000 en 1000. Hoy se manda la lista completa de movimientos, que tiene el mismo límite del issue #20. Ese issue sigue abierto por el resumen de ventas.

Diferencia conocida: la vista decide si hay costo línea por línea, con el costo repartido a 4 decimales, y el comparativo producto por producto de cada venta, con su costo entero. Solo difieren cuando la parte de una línea da 0.0000 y el total del producto no es 0, lo que pide costos y cantidades mínimos.

Descartado: sumar la vista `rpt_ventas_lineas` por sede. Calcula sus repartos sobre todas las ventas antes de filtrar por fecha, y sumaría trabajo a una consulta que no lo necesita.

### D5. La respuesta del comparativo

Cada fila y el total agregan `ventaSinCosto`. `margenBruto` llega vacío si la sede solo vendió productos sin costo, y en el total se suman las sedes que tienen margen. Sin el módulo de inventario los dos llegan vacíos y `noDisponibles` nombra `MARGEN_BRUTO`, como hoy.

### D6. Con el permiso de costos

`permiso-costos-y-ganancia` está aprobado y sin programar. `ventaSinCosto` solo sirve para leer el margen, así que se reserva junto con él: se marca como campo de costo en la fuente, y en el comparativo se oculta con `MARGEN_BRUTO`. Lo hace el cambio que se programe segundo.

## Risks / Trade-offs

- [La ganancia de las sedes baja al actualizar] → Es la corrección, tanto por las ventas sin costo como por el envío. `ventaSinCosto` explica la primera parte, y las notas de la versión, las dos.
- [Un reporte guardado muestra otro promedio o un porcentaje más bajo] → Se documenta con la fórmula correcta.
- [El comparativo lee las líneas de hasta 366 días] → Es el mismo rango y la misma consulta de la rentabilidad. Se mide el tiempo antes y después.

## Migration Plan

- Migración de empresa con el número que siga: `CREATE OR REPLACE VIEW`, con la columna nueva al final.
- Volver atrás: el código anterior funciona con la vista nueva, porque no usa la columna agregada.
