# Diseño: Cuadrar el stock al revertir movimientos y mudar almacenes

## Context

Sale de leer `main` de GitHub (`332b168`). Nada se ha reproducido todavía: las pruebas van primero.

- **#39.** `revertirMovimiento` lee el movimiento con `findById`, espera el bloqueo de los productos y lo vuelve a leer con `findById`. La segunda lectura devuelve el objeto que Hibernate ya tenía en memoria, así que no ve la reversión que terminó mientras esperaba.
- **#40.** Editar un almacén ya bloquea su fila (`almacenPorCambiar`), pero mover stock no. Tampoco la bloquea el cierre de una sede: carga sus almacenes y los guarda inactivos con todas sus columnas, también la sede.
- **#41.** `TrasladosServicio.detalle` llama a `sedes.resolver`, que responde 403.

## Goals / Non-Goals

**Goals:** que el stock cambie una sola vez por operación y siempre en la sede que se revisó.

**Non-Goals:** reparar datos anteriores, decidir qué movimientos se revierten a mano (#19) o cambiar cómo se anulan ventas, traslados y recepciones.

## Decisions

### D1. Bloquear el movimiento antes de mirar su estado

`revertirMovimiento` lee el movimiento con bloqueo (`PESSIMISTIC_WRITE`) como primera lectura. La segunda solicitud espera, lee el estado vigente y responde 409. Vale para la reversión manual y la interna. La regla del #19, que rechaza los movimientos de un documento, se mantiene donde ese cambio la deje: el motivo y la clave de un movimiento no cambian, así que no necesita el bloqueo.

De respaldo, un índice único sobre `movimiento.revierte_a` donde no es nulo. Si una base ya tuviera dos reversiones del mismo movimiento, la migración fallaría: se busca antes (tarea 2.1). El sistema aún no está desplegado.

### D2. Fijar el almacén mientras se mueve su stock

`MotorInventario.bloquear` recibe también los almacenes de la operación. Después de bloquear los productos, lee cada almacén en orden de identificador con `FOR SHARE`. Varios movimientos pueden compartir ese bloqueo, así que las ventas no se esperan entre sí por el almacén; solo esperan a una mudanza o a un cierre.

Con el almacén fijo se compara su sede y su estado con los que se leyeron al empezar, que son los que se autorizaron. Si cambiaron, 409 `ALMACEN_CAMBIO`: "El almacén cambió mientras se registraba la operación; vuelva a intentarlo". La lectura trae solo esas dos columnas, no la entidad, para no repetir el error del #39.

Todas las operaciones de stock pasan por `motor.bloquear`: ingresos, salidas, transferencias, ajustes, reversiones, traslados, ventas y devoluciones. Las reservas de la tienda web también lo usan, pero no mueven stock y siguen bloqueando solo los productos.

Descartado: bloquear en `AlmacenesApi.activoRequerido`. También se usa al registrar una recepción o configurar la tienda web, que no mueven stock.

### D3. No mudar un almacén con mercadería en camino

`actualizar` ya rechaza la mudanza si hay stock. Se agrega la misma respuesta si tiene un traslado `EN_TRANSITO` que salió de él, porque al anularlo la mercadería vuelve ahí. El despacho fija el almacén (D2), así que un traslado no puede salir a la vez sin que uno de los dos lo note.

El almacén de destino se elige al recibir, por lo que un traslado que viene no impide la mudanza.

### D4. Cerrar una sede

Orden de bloqueo, siempre el mismo para que dos operaciones no se esperen entre sí: **primero la sede, luego los almacenes por identificador**.

1. `SedesServicio.cambiarEstado` bloquea la fila de la sede antes de leer su estado.
2. Al desactivar, publica un evento nuevo, `SedePorDesactivarse`, antes de buscar pendientes. `almacenes` responde bloqueando los almacenes de esa sede.
3. Se buscan los pendientes y, si no hay, se cierra como hoy. Los almacenes ya están bloqueados y leídos con su sede vigente.

Crear, mudar o reactivar un almacén fija antes la sede donde va a quedar, con `FOR SHARE`, y vuelve a comprobar que esté activa. Así no queda un almacén activo en una sede recién cerrada. Al reactivar, si la sede del almacén cambió entre las dos lecturas, responde 409 `ALMACEN_CAMBIO`. El acceso a la sede actual se revisa antes de fijar nada, para que un almacén ajeno siga dando 403.

Un movimiento toma productos y luego almacenes; una mudanza o un cierre nunca toman productos. No se forma un ciclo.

### D5. El detalle de un traslado ajeno es 404

Mismo error que un traslado inexistente. Recibir y anular siguen en 403, que es la regla para escribir. Ninguna prueba actual espera el 403 del detalle: los de `TrasladosTest` son de escrituras, del filtro por sede y del módulo apagado.

## Correcciones de la revisión de seguridad

- La reversión a mano pasa a `motor.bloquear` los almacenes que leyó al revisar el acceso, sin volver a leerlos, para no depender de lo que Hibernate tenga en memoria.
- `SedeConsulta.fijarParaEscribir` incluye la revisión de acceso de `resolverParaEscribir`: no se puede fijar una sede sin acceso a ella.
- Queda fuera, como dice la propuesta: un despacho en curso hacia una sede que se cierra a la vez puede dejar un traslado en camino hacia una sede inactiva, que solo se puede anular.

## Risks / Trade-offs

- [Una mudanza o un cierre esperan a que terminen las ventas en curso del almacén] → Son segundos, y son operaciones poco frecuentes.
- [Más bloqueos por operación] → Una lectura más por movimiento. Se mide con la prueba de salidas simultáneas (tarea 3.2).

## Migration Plan

Una migración de empresa, con el número que siga, que crea el índice único. Volver a una versión anterior no exige quitarlo.
