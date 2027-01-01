# Design

## Context

Las vistas de catálogo e inventario se arman en cinco clases y salen con `INVENTARIO:VER` o con el permiso de cada operación. Todas incluyen el costo:

| Vista | Campos |
|---|---|
| Producto, suelto o como variante | `costo`, `margen`, `margenPorcentaje` y `MARGEN_NEGATIVO` en `advertencias` |
| Modelo | `costo` |
| Línea de movimiento y línea de kárdex | `costoUnitario`, `costoPromedio` |
| Línea de traslado | `costoUnitario`, `costoDiferencia` |
| Pérdida de traslado | `costoUnitario`, `costoTotal` |

Las búsquedas no aceptan ordenar ni filtrar por costo. Entre módulos, el costo viaja por `CatalogoApi` e `InventarioApi`, que no son vistas.

## Goals / Non-Goals

**Goals:**
- Que el cajero, el almacenero y la encargada de sede no reciban costos en las consultas ni en las operaciones de inventario.
- Que el almacenero pueda seguir anotando lo que costó un ingreso.

**Non-Goals:**
- Cambiar cómo se calcula el costo promedio, el margen o el precio sugerido.
- Ocultar los costos de compras, precios, campañas o simuladores.

## Decisions

### D1. Dos reglas, una por lugar
`Costos.visibles()` sigue siendo solo `INVENTARIO:COSTOS`, y vale en el kárdex, los movimientos y los traslados. `Costos.visiblesEnFicha()` acepta también `INVENTARIO:PRECIOS`, y vale en productos y modelos.
Quien pone el costo y el precio necesita ver el costo y el margen que resultan. El kárdex y los traslados muestran cuánto se pagó en cada ingreso, que es otra información.
Descartado: que `INVENTARIO:PRECIOS` incluya a `INVENTARIO:COSTOS`. Abriría también la ganancia en los reportes.

### D2. Se quita al armar la vista
Cada clase tiene un solo punto donde arma su vista. Ahí el costo queda nulo, y el JSON omite los nulos. Así ninguna operación, presente o futura, lo devuelve por olvido, y los cálculos internos no cambian.
Descartado: un filtro en cada controlador. Habría que repetirlo en unas veinte rutas.

### D3. El campo falta, no llega en cero
Un costo 0 significa que al producto le falta el costo. Mandar 0 a quien no puede verlo sería un dato falso. La pantalla sabe por los permisos de la sesión si falta el dato o no se puede ver, así que no hace falta una marca en la respuesta.

### D4. La advertencia también se quita
`MARGEN_NEGATIVO` dice que el costo es mayor que el precio. Solo la recibe quien ve el costo de la ficha.

### D5. El ingreso no devuelve el costo recién escrito
Quien registra un ingreso con costo y sin el permiso recibe la línea sin costo. El promedio tampoco llega: junto con la cantidad y el saldo permitiría calcular el costo anterior. Repetir la solicitud con la misma clave responde igual.
Un error en el costo, por ejemplo uno negativo, se sigue informando: la persona acaba de escribirlo.

## Risks / Trade-offs

- [El almacenero no puede comprobar el costo que anotó] → la pantalla lo muestra antes de guardar. Después lo corrige quien tiene el permiso.
- [El almacenero todavía ve costos en pedidos y recepciones de compra] → queda fuera y se decide aparte.
- [Un rol existente pierde el costo al actualizar] → se avisa en el README. Se resuelve dando `INVENTARIO:COSTOS`.
- [Quien tiene `PRECIOS:VER` o `PRECIOS:CAMBIAR` ve el costo en la pantalla Precios] → es lo que esa pantalla muestra. Hay que tenerlo en cuenta al armar los roles.
- [Una vista nueva olvida ocultarlo] → una prueba recorre las respuestas de catálogo e inventario con un rol sin el permiso y busca los nombres de los campos.

## Migration Plan

- Sin migraciones. El rol de administración ya tiene los dos permisos.
- Volver atrás: el código anterior vuelve a entregar los costos.
