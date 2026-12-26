# Propuesta: Cuadrar el stock al revertir movimientos y mudar almacenes

## Why

La revisión de caja e inventario por sede (#15) dejó anotados cuatro errores anteriores a ese cambio. Tres pueden descuadrar el stock:

- **#38:** se puede revertir a mano el movimiento de un traslado. El stock vuelve, pero el traslado sigue su curso y la mercadería se cuenta dos veces.
- **#39:** dos reversiones del mismo movimiento a la vez pueden aplicarse las dos.
- **#40:** un almacén puede cambiar de sede, o quedar cerrado, mientras se mueve su stock o con un traslado suyo en camino.
- **#41:** consultar un traslado de otra sede responde 403 y no 404, y así confirma que existe.

## What Changes

- **BREAKING**: el movimiento que creó un traslado, una venta, una devolución de venta o una recepción de compra ya no se revierte a mano. Responde 409 `MOVIMIENTO_CON_ORIGEN` y dice cómo corregirlo. Los ingresos, salidas, transferencias y ajustes hechos a mano se revierten como hoy.
- Un movimiento se revierte una sola vez, aunque lleguen dos solicitudes juntas. La segunda recibe 409.
- **BREAKING**: un almacén con un traslado en camino que salió de él no cambia de sede (409).
- Si un almacén cambia de sede o se desactiva mientras se registra un movimiento, el movimiento se rechaza con 409 `ALMACEN_CAMBIO` y no toca el stock.
- Cerrar una sede ya no deshace la mudanza simultánea de un almacén, ni deja un almacén activo en la sede cerrada.
- **BREAKING**: consultar un traslado que no sale de las sedes del usuario ni va hacia ellas responde 404. Cambiarlo sigue respondiendo 403.

La reversión a mano de ventas, devoluciones y compras es uno de los cuatro hallazgos del #19. Se incluye porque es la misma regla en el mismo lugar, y el #38 pide resolverlos juntos. El resto del #19 sigue abierto.

Fuera de alcance:
- los otros tres hallazgos del #19;
- corregir movimientos que ya se revirtieron dos veces o a mano;
- que alguien abra una caja o despache un traslado hacia una sede justo mientras se cierra;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/movimientos-inventario`: qué se revierte a mano, una sola reversión, y el almacén que cambia durante un movimiento.
- `tienda/almacenes-ubicaciones`: mudanza con traslados en camino, y mudanza durante el cierre de una sede.
- `tienda/traslados-sedes`: consulta de un traslado de otra sede.

## Impact

- **Backend:** `inventario` (`MovimientosServicio`, `MotorInventario`, `TrasladosServicio`), `almacenes` (`AlmacenesServicio`) y, en plataforma, `SedesServicio`. En `compartido`, un evento nuevo y dos consultas.
- **Base de datos:** una migración de empresa con un índice único.
- **API:** las mismas rutas. Dos códigos de error nuevos y un 404 en lugar de un 403.
- **Otros cambios:** se programa sobre `limitar-caja-e-inventario-por-sede` (#15), que ya está en `main` de GitHub. `no-redondear-cantidades-del-inventario` (#34) toca los mismos servicios: van uno después del otro, en cualquier orden.
- **Issues:** #38, #39, #40, #41 y una parte del #19.
