# Design

## Context

`InventarioApi.costosDeSalida` da el costo de lo que salió por cada venta, leído del kárdex. Cada salida guarda el costo promedio del producto en ese momento, y un producto sin costo tiene promedio 0. Por eso el costo que falta no llega vacío: llega como 0.00.

`ResultadosCampanaServicio.sumar` y `HistorialVentas.lineas` usan ese 0, y también ponen 0 si la venta no tiene movimiento de inventario. Las dos formas de registrar una venta (`VentasServicio`, en tienda y desde un pedido web) crean siempre el movimiento, así que en la práctica el caso real es el del costo 0.

En la simulación con cupo, `limitarCupo` ajusta el descuento producto por producto y su total sale bien. `escalarTotal`, que se usa por canal, solo recibe el total del canal y recalcula el margen como venta neta menos costo.

Todo esto se vio leyendo el código. Falta reproducirlo con pruebas.

## Goals / Non-Goals

**Goals:** que ningún margen de campañas y simuladores cuente como ganancia una venta sin costo, y que se sepa qué falta.

**Non-Goals:** adivinar el costo que falta.

## Decisions

### D1. Una venta sin costo es la que salió con costo 0

Una línea no tiene costo si no hay movimiento o si el costo de su producto en esa salida es 0. Es la misma regla de `PreciosApi.costosBase`, que trata igual un costo vacío y uno en 0, y así lo simulado y lo real coinciden.

Un producto que de verdad costó 0, como un regalo del proveedor, también cuenta como sin costo. No se pueden distinguir con lo que guarda el kárdex.

Descartado: usar el costo actual del producto cuando falta el de la salida. La rentabilidad promete el costo del momento de la venta, y una compra posterior cambiaría ventas pasadas.

### D2. El margen suma solo lo que tiene costo

Es la regla de #24. Si nada de lo vendido tiene costo, `costo` y `margen` quedan vacíos. Si no se vendió nada, siguen en 0.

Ejemplo con 10 polos de 40.00 y costo 22.00, y 10 bolsas de 5.00 sin costo:

| | Hoy | Con el cambio |
|---|---|---|
| Venta neta | 450.00 | 450.00 |
| Costo | 220.00 | 220.00 |
| Margen | 230.00 | 180.00 |
| Margen sobre la venta | 51.11 % | 45.00 % |

La regla va por línea vendida, no por producto. Si un producto se vendió primero sin costo y después con costo, cuenta solo la segunda parte.

Descartado: dejar vacío todo el margen si falta un costo. Un solo producto dejaría sin respuesta a la campaña entera.

### D3. La respuesta dice qué falta

- `Cifras`, en los resultados de una campaña, agrega `unidadesSinCosto` y `netoSinCosto`, en el total, por canal y en el período base.
- `Resultados` agrega `productosSinCosto`, con id, código, nombre, unidades y venta neta de lo vendido sin costo en la campaña. La pantalla arma con eso el aviso.
- `Fila` y `Totales`, en la rentabilidad, agregan `unidadesSinCosto` y `ventaNetaSinCosto`.

### D4. Porcentajes y orden de la rentabilidad

- El margen sobre la venta se divide entre la venta neta con costo. Dividirlo entre toda la venta mostraría un porcentaje más bajo que el real.
- Una fila sin margen tampoco tiene porcentajes ni participación. Al ordenar por margen o por margen sobre la venta va al final, sin importar cuánto vendió.
- Sus unidades y su venta siguen contando, y se ordena como siempre por venta o unidades.

### D5. La comparación deja vacío el margen real

Una fila compara lo estimado de todas las unidades con lo real. Si lo real suma solo una parte, la desviación saldría falsa. Por eso el margen real y la desviación quedan vacíos, como ya hace la comparación cuando un producto no tiene costo. Se aplica a cada producto, promoción y canal con alguna venta sin costo, y al total si le pasa a alguna fila. Cada fila agrega `realSinCosto`, y el archivo, la columna "Venta real sin costo".

La regla actual no cambia: si lo que no tiene costo es el producto simulado, en una campaña también se vacía lo estimado de los grupos.

Descartado: el margen parcial de D2. Sirve para leer un resultado, no para restarle una estimación completa.

### D6. El cupo se ajusta por producto también en cada canal

`SimulacionServicio` ya simula cada canal con sus productos, pero se queda solo con el total. Conservará el resultado del canal hasta aplicar el cupo, y usará el mismo ajuste por producto que `limitarCupo`, con la proporción de toda la promoción. `escalarTotal` se elimina.

El descuento de un canal con varios productos puede cambiar en céntimos, porque ahora se redondea por producto, igual que en el total.

Descartado: guardar en cada total el descuento de los productos con costo. Agrega un dato a la respuesta solo para un cálculo interno.

## Risks / Trade-offs

- [El margen de una campaña baja al actualizar] → Es la corrección. `netoSinCosto` explica la diferencia, y se documenta.
- [Rentabilidad y reportes personalizados muestran márgenes distintos si hay ventas sin costo] → Queda documentado hasta que se corrija `VENTAS_LINEAS`.
- [Una pantalla que espera siempre un número] → El frontend aún no está construido; el README dirá cuándo llegan vacíos.
- [Un escenario de promoción guardado conserva el margen por canal anterior] → Se documenta: hay que simular otra vez.

## Migration Plan

Sin migración.
