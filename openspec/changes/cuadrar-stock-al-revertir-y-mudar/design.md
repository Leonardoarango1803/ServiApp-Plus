# Diseño: Cuadrar el stock al revertir movimientos y mudar almacenes

## Context

Sale de leer `main` de GitHub (`332b168`). Nada se ha reproducido todavía: las pruebas van primero.

- **#38.** `revertirDeMisSedes` revisa las sedes, y `revertirMovimiento` solo rechaza una reversión de otra reversión. No mira qué creó el movimiento.
- **#39.** `revertirMovimiento` lee el movimiento con `findById`, espera el bloqueo de los productos y lo vuelve a leer con `findById`. La segunda lectura devuelve el objeto que Hibernate ya tenía en memoria, así que no ve la reversión que terminó mientras esperaba.
- **#40.** Editar un almacén ya bloquea su fila (`almacenPorCambiar`), pero mover stock no. Tampoco la bloquea el cierre de una sede: carga sus almacenes y los guarda inactivos con todas sus columnas, también la sede.
- **#41.** `TrasladosServicio.detalle` llama a `sedes.resolver`, que responde 403.

## Goals / Non-Goals

**Goals:** que el stock cambie una sola vez por operación y siempre en la sede que se revisó.

**Non-Goals:** reparar datos anteriores, o cambiar cómo se anulan ventas, traslados y recepciones.

## Decisions

### D1. Lo que creó otro registro se corrige en ese registro

La ruta de reversión manual rechaza estos movimientos, después de revisar la sede:

| Origen | Cómo se reconoce | Qué dice el error |
|---|---|---|
| Traslado | Motivos `TRASLADO_ENVIO`, `TRASLADO_RECEPCION`, `TRASLADO_ANULACION` | En camino, anúlelo; si ya se recibió, registre otro traslado |
| Venta | Motivo `VENTA` | Anule la venta o registre una devolución |
| Devolución de venta | Motivo `DEVOLUCION_VENTA` | Corríjalo con un ajuste de inventario |
| Recepción de compra | Motivo `COMPRA` y clave `recepcion:<id>` | Corríjalo con un ajuste de inventario |

Los motivos de traslado, venta y devolución solo los pone el sistema. `COMPRA` también se elige a mano, y por eso se mira además la clave que pone la recepción. Un ingreso manual por compra se sigue revirtiendo. Corregir una recepción aprobada con un ajuste ya es la regla de `tienda/recepcion-mercaderia`.

La anulación de una venta usa el método interno `revertir`, que no cambia.

Descartado: que revertir el movimiento anule también el traslado o la venta. Anular pide otro permiso y un motivo, y una venta mueve además dinero.

### D2. Bloquear el movimiento antes de mirar su estado

`revertirMovimiento` lee el movimiento con bloqueo (`PESSIMISTIC_WRITE`) como primera lectura. La segunda solicitud espera, lee el estado vigente y responde 409. Vale para la reversión manual y la interna.

De respaldo, un índice único sobre `movimiento.revierte_a` donde no es nulo. Si una base ya tuviera dos reversiones del mismo movimiento, la migración fallaría: se busca antes (tarea 2.2). El sistema aún no está desplegado.

### D3. Fijar el almacén mientras se mueve su stock

`MotorInventario.bloquear` recibe también los almacenes de la operación. Después de bloquear los productos, lee cada almacén en orden de identificador con `FOR SHARE`. Varios movimientos pueden compartir ese bloqueo, así que las ventas no se esperan entre sí por el almacén; solo esperan a una mudanza o a un cierre.

Con el almacén fijo se compara su sede y su estado con los que se leyeron al empezar, que son los que se autorizaron. Si cambiaron, 409 `ALMACEN_CAMBIO`: "El almacén cambió mientras se registraba la operación; vuelva a intentarlo". La lectura trae solo esas dos columnas, no la entidad, para no repetir el error del #39.

Todas las operaciones de stock pasan por `motor.bloquear`: ingresos, salidas, transferencias, ajustes, reversiones, traslados, ventas y devoluciones. Las reservas de la tienda web también lo usan, pero no mueven stock y siguen bloqueando solo los productos.

Descartado: bloquear en `AlmacenesApi.activoRequerido`. También se usa al registrar una recepción o configurar la tienda web, que no mueven stock.

### D4. No mudar un almacén con mercadería en camino

`actualizar` ya rechaza la mudanza si hay stock. Se agrega la misma respuesta si tiene un traslado `EN_TRANSITO` que salió de él, porque al anularlo la mercadería vuelve ahí. El despacho fija el almacén (D3), así que un traslado no puede salir a la vez sin que uno de los dos lo note.

El almacén de destino se elige al recibir, por lo que un traslado que viene no impide la mudanza.

### D5. Cerrar una sede

Orden de bloqueo, siempre el mismo para que dos operaciones no se esperen entre sí: **primero la sede, luego los almacenes por identificador**.

1. `SedesServicio.cambiarEstado` bloquea la fila de la sede antes de leer su estado.
2. Al desactivar, publica un evento nuevo, `SedePorDesactivarse`, antes de buscar pendientes. `almacenes` responde bloqueando los almacenes de esa sede.
3. Se buscan los pendientes y, si no hay, se cierra como hoy. Los almacenes ya están bloqueados y leídos con su sede vigente.

Crear, mudar o reactivar un almacén fija antes la sede donde va a quedar, con `FOR SHARE`, y vuelve a comprobar que esté activa. Así no queda un almacén activo en una sede recién cerrada. Al reactivar, si la sede del almacén cambió entre las dos lecturas, responde 409 `ALMACEN_CAMBIO`. El acceso a la sede actual se revisa antes de fijar nada, para que un almacén ajeno siga dando 403.

Un movimiento toma productos y luego almacenes; una mudanza o un cierre nunca toman productos. No se forma un ciclo.

### D6. El detalle de un traslado ajeno es 404

Mismo error que un traslado inexistente. Recibir y anular siguen en 403, que es la regla para escribir. Ninguna prueba actual espera el 403 del detalle: los de `TrasladosTest` son de escrituras, del filtro por sede y del módulo apagado.

## Risks / Trade-offs

- [Alguien corrige hoy una recepción o una devolución revirtiendo su movimiento] → Desde ahora usa un ajuste, que deja el mismo stock pero no recalcula el costo promedio. El error lo dice.
- [Una mudanza o un cierre esperan a que terminen las ventas en curso del almacén] → Son segundos, y son operaciones poco frecuentes.
- [Más bloqueos por operación] → Una lectura más por movimiento. Se mide con la prueba de salidas simultáneas (tarea 3.2).

## Migration Plan

Una migración de empresa, con el número que siga, que crea el índice único. Volver a una versión anterior no exige quitarlo.
