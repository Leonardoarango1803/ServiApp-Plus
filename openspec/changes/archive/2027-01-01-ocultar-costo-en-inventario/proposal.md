# Proposal

## Why

Quien tiene `INVENTARIO:VER` recibe el costo y el margen en las consultas de inventario (issue #76). El cajero necesita ese permiso para buscar productos y el almacenero para trabajar, y el diseño dice que ninguno los ve. `permiso-costos-y-ganancia` (#30) creó el permiso "Ver costos y ganancia" y lo aplicó solo a los reportes.

## What Changes

- **BREAKING:** sin `INVENTARIO:COSTOS`, los costos dejan de llegar en:
  - **Productos y modelos:** el costo, el margen, su porcentaje y la advertencia de margen negativo.
  - **Kárdex y movimientos:** el costo unitario y el costo promedio de cada línea.
  - **Traslados:** el costo unitario y el de lo que faltó, también en la consulta de pérdidas. Las cantidades sí llegan.
- **Quien pone precios ve el costo en la ficha.** `INVENTARIO:PRECIOS` basta para ver el costo y el margen de productos y modelos. No abre el kárdex ni los traslados valorizados.
- **El almacenero puede anotar el costo de un ingreso, pero después no lo ve.** La respuesta al registrar un ingreso tampoco lo devuelve. El costo anotado se guarda y se promedia como hoy.
- Vale para toda respuesta que trae esos datos, no solo las consultas: crear, editar, activar, generar variantes, ingresar, sacar, transferir, ajustar, revertir, trasladar, recibir y anular.

Fuera de alcance:
- **Compras.** Quien tiene `COMPRAS:ANOTAR` o `COMPRAS:RECIBIR` ve el costo en los pedidos y las recepciones. Necesita su propia decisión.
- **La pantalla Precios,** que muestra costos y metas con `PRECIOS:VER` o `PRECIOS:CAMBIAR`: sin ellos no cumple su función.
- **Campañas y simuladores,** que siguen con sus permisos.
- **Las pantallas,** que se construyen con el frontend.

## Capabilities

### New Capabilities

### Modified Capabilities
- `tienda/catalogo-productos`: quién ve el costo y el margen de productos y modelos.
- `tienda/movimientos-inventario`: quién ve el costo en el kárdex y los movimientos.
- `tienda/traslados-sedes`: quién ve el costo de un traslado y de sus pérdidas.

## Impact

- `catalogo`: `ProductosServicio` y `ModelosServicio`, donde se arma cada vista.
- `inventario`: `ConsultasInventario`, `MovimientosServicio` y `TrasladosServicio`, también donde se arma la vista.
- `compartido/seguridad/Costos`: una segunda consulta, para la ficha.
- API: las mismas rutas. Los campos de costo faltan cuando la persona no puede verlos. Sin errores nuevos.
- Base de datos: sin migraciones ni permisos nuevos.
- `backend/README.md`, `PROTOTYPE/diseno/05-productos-y-almacen/DISENO.md`.
- Issue: #76.
