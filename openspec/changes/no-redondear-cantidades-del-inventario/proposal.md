# Propuesta: No redondear las cantidades del inventario sin avisar

## Why

El stock se guarda con 3 decimales y el costo con 4. El ingreso por archivo ya rechaza lo que no cabe (#23), pero las demás operaciones lo aceptan y la base lo redondea sin avisar. Una cantidad de `1.2345` entra como otra, y `0.0004` pasa la regla de "mayor que cero" y deja un movimiento de cantidad cero.

El issue #34 lo reporta en el ingreso masivo. Al leer el código, pasa igual en el ingreso normal, las salidas, las transferencias, los ajustes por conteo, los traslados entre sedes, las ventas y las devoluciones.

## What Changes

- **BREAKING**: una cantidad que no cabe en 3 decimales da error en su línea y no mueve el stock. Vale para ingresos, ingreso masivo, salidas, transferencias, ajustes y traslados (despacho, solicitud y recepción).
- **BREAKING**: un costo con más de 4 decimales da error en su línea en los ingresos.
- Con presentación, se revisa la cantidad ya convertida a unidades del producto, que es la que se guarda: 0.5 cajas de 12 son 6 y entran; 0.5 de una presentación de 0.333 son 0.1665 y dan error.
- **BREAKING**: una venta o una devolución con una cantidad que no cabe también se rechaza completa, porque mueve stock.
- Los ceros finales no cuentan: `1.5000` vale.

Fuera de alcance:
- las líneas de compras y de pedidos de compra, la cantidad que el equipo baja en un pedido web y el factor de una presentación, que también se guardan redondeados pero no crean un movimiento de stock al registrarse;
- los movimientos ya registrados, que no se tocan;
- la lectura del archivo, que ya cumple la regla;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/movimientos-inventario`: cantidades y costos que no caben se rechazan en vez de redondearse.
- `tienda/traslados-sedes`: lo mismo al despachar, pedir y recibir.

## Impact

- **Backend:** `MovimientosServicio` y `TrasladosServicio`, con una sola regla compartida dentro del módulo `inventario`. Sin migración ni dependencias nuevas.
- **API:** las mismas rutas y formatos de error. Quien hoy envía decimales de más recibe un error de línea: 422 `LINEAS_INVALIDAS` en los movimientos y ventas, y 400 `VALIDACION` en los traslados y devoluciones.
- **Otros cambios:** se programa sobre `limitar-caja-e-inventario-por-sede` (#15), que ya está en `main` de GitHub y toca los mismos dos servicios. Antes hay que traer ese commit.
- **Issue:** #34.
