# Propuesta: Cuadrar el stock al revertir movimientos y mudar almacenes

## Why

La revisión de caja e inventario por sede (#15) dejó anotados errores anteriores a ese cambio. Aquí se corrigen tres; los dos primeros pueden descuadrar el stock:

- **#39:** dos reversiones del mismo movimiento a la vez pueden aplicarse las dos.
- **#40:** un almacén puede cambiar de sede, o quedar cerrado, mientras se mueve su stock o con un traslado suyo en camino.
- **#41:** consultar un traslado de otra sede responde 403 y no 404, y así confirma que existe.

## What Changes

- Un movimiento se revierte una sola vez, aunque lleguen dos solicitudes juntas. La segunda recibe 409.
- **BREAKING**: un almacén con un traslado en camino que salió de él no cambia de sede (409).
- Si un almacén cambia de sede o se desactiva mientras se registra un movimiento, el movimiento se rechaza con 409 `ALMACEN_CAMBIO` y no toca el stock.
- Cerrar una sede ya no deshace la mudanza simultánea de un almacén, ni deja un almacén activo en la sede cerrada.
- **BREAKING**: consultar un traslado que no sale de las sedes del usuario ni va hacia ellas responde 404. Cambiarlo sigue respondiendo 403.

El #38, no revertir a mano el movimiento de un traslado, se corrige en `proteger-reversion-chat-y-avisos` (#19) junto con los de ventas, devoluciones y compras. Lo decidió el dueño el 2026-12-25, porque es la misma regla en el mismo lugar.

Fuera de alcance:
- qué movimientos no se revierten a mano (#19 y #38);
- corregir movimientos que ya se revirtieron dos veces;
- que alguien abra una caja o despache un traslado hacia una sede justo mientras se cierra;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/movimientos-inventario`: una sola reversión por movimiento, y el almacén que cambia durante un movimiento.
- `tienda/almacenes-ubicaciones`: mudanza con traslados en camino, y mudanza durante el cierre de una sede.
- `tienda/traslados-sedes`: consulta de un traslado de otra sede.

## Impact

- **Backend:** `inventario` (`MovimientosServicio`, `MotorInventario`, `TrasladosServicio`), `almacenes` (`AlmacenesServicio`) y, en plataforma, `SedesServicio`. En `compartido`, un evento nuevo y dos consultas.
- **Base de datos:** una migración de empresa con un índice único.
- **API:** las mismas rutas. Un código de error nuevo y un 404 en lugar de un 403.
- **Otros cambios:** se programa sobre `limitar-caja-e-inventario-por-sede` (#15), que ya está en `main` de GitHub. `no-redondear-cantidades-del-inventario` (#34) toca los mismos servicios: van uno después del otro, en cualquier orden. `proteger-reversion-chat-y-avisos` (#19) cambia el mismo método de reversión y va antes.
- **Issues:** #39, #40 y #41.
