# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Partir de `main` de GitHub, que ya incluye `limitar-caja-e-inventario-por-sede`. Debe incluir también `proteger-reversion-chat-y-avisos` (#19), que cambia el mismo método. Se trae cuando el dueño lo pida; sin eso no se empieza.
- [ ] 1.2 Crear `ReversionesInventarioTest` en el paquete `inventario` con dos reversiones simultáneas del mismo movimiento. Se fuerza el cruce con otra conexión que retiene el bloqueo de los productos, como en `InventarioPorSedeTest.unaMudanzaSimultaneaDelAlmacenNoSePierde`. Verificar que hoy se aplican las dos. Si no se reproduce, detenerse y avisar al dueño.
- [ ] 1.3 Crear `MudanzasAlmacenTest` en el paquete `almacenes`: los dos escenarios de un movimiento y una mudanza a la vez, la mudanza con un traslado en camino y ya recibido, y los dos del cierre de una sede. Verificar que fallan.
- [ ] 1.4 Agregar a `TrasladosTest` el detalle ajeno con 404 y el propio con 200. Verificar que el primero falla.

## 2. Corrección

- [ ] 2.1 Bloquear el movimiento en la primera lectura y crear la migración del índice único, con el número que siga (D1). Antes, buscar `revierte_a` repetidos en las bases locales. Revisar si `EsquemaAnterior` necesita deshacerla. Verificar con 1.2 en verde.
- [ ] 2.2 `MotorInventario.bloquear` con los almacenes y `ALMACEN_CAMBIO` (D2), en todas las operaciones que mueven stock.
- [ ] 2.3 Mudanza con traslados en camino (D3) y cierre de una sede con el orden de bloqueo de D4. Verificar con 1.3 en verde.
- [ ] 2.4 `TrasladosServicio.detalle` con 404 (D5). Verificar con 1.4 en verde.

## 3. Documentación y verificación

- [ ] 3.1 Actualizar `backend/README.md`: una sola reversión por movimiento, `ALMACEN_CAMBIO`, la mudanza con traslados y el 404 del detalle.
- [ ] 3.2 Correr los paquetes `inventario`, `almacenes`, `ventas`, `compras` y `tiendaweb`, las clases de sedes de `plataforma`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde. Comparar el tiempo de `salidasConcurrentesNoDejanSaldosInconsistentes` antes y después.
- [ ] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25. Ese día decidió pasar el #38 al cambio del #19 y se quitó de aquí; lo demás no cambió. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #39`, `Closes #40` y `Closes #41`, cuando el dueño lo pida.
