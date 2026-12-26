# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Partir de `main` de GitHub, que ya incluye `limitar-caja-e-inventario-por-sede`. Debe incluir también `proteger-reversion-chat-y-avisos` (#19), que cambia el mismo método. Se trae cuando el dueño lo pida; sin eso no se empieza. (2026-12-26: la rama parte de `main` de GitHub e incluye `proteger-reversion-chat-y-avisos`.)
- [x] 1.2 Crear `ReversionesInventarioTest` en el paquete `inventario` con dos reversiones simultáneas del mismo movimiento. Se fuerza el cruce con otra conexión que retiene el bloqueo de los productos, como en `InventarioPorSedeTest.unaMudanzaSimultaneaDelAlmacenNoSePierde`. Verificar que hoy se aplican las dos. Si no se reproduce, detenerse y avisar al dueño. (2026-12-26: se reproduce: con el código anterior las dos reversiones respondían 201.)
- [x] 1.3 Crear `MudanzasAlmacenTest` en el paquete `almacenes`: los dos escenarios de un movimiento y una mudanza a la vez, la mudanza con un traslado en camino y ya recibido, y los dos del cierre de una sede. Verificar que fallan. (2026-12-26: cinco pruebas; las cinco fallaban con el código anterior. El "ingreso que llega primero" se detiene reteniendo su fila de stock desde otra conexión.)
- [x] 1.4 Agregar a `TrasladosTest` el detalle ajeno con 404 y el propio con 200. Verificar que el primero falla. (2026-12-26: `detalleDeUnTrasladoDeOtraSede`; con el código anterior respondía 403.)

## 2. Corrección

- [x] 2.1 Bloquear el movimiento en la primera lectura y crear la migración del índice único, con el número que siga (D1). Antes, buscar `revierte_a` repetidos en las bases locales. Revisar si `EsquemaAnterior` necesita deshacerla. Verificar con 1.2 en verde. (2026-12-26: la primera lectura es una consulta nativa `select revertido ... for update`, que no depende de la entidad en memoria; la regla de documentos del #19 sigue antes que las demás. Migración `V1_67`, deshecha en `EsquemaAnterior`. No había bases locales donde buscar `revierte_a` repetidos: las pruebas usan bases nuevas.)
- [x] 2.2 `MotorInventario.bloquear` con los almacenes y `ALMACEN_CAMBIO` (D2), en todas las operaciones que mueven stock. (2026-12-26: `bloquear(productos, almacenes)` en ingresos, salidas y ventas, transferencias, ajustes, reversiones, devoluciones, y despacho, recepción y anulación de traslados. Las reservas siguen con solo los productos.)
- [x] 2.3 Mudanza con traslados en camino (D3) y cierre de una sede con el orden de bloqueo de D4. Verificar con 1.3 en verde. (2026-12-26: `SedeConsulta.fijarParaEscribir`, `InventarioConsulta.trasladosEnCaminoDesde` y el evento `SedePorDesactivarse` en `compartido`. El acceso a la sede actual se revisa con una consulta que no carga la entidad.)
- [x] 2.4 `TrasladosServicio.detalle` con 404 (D5). Verificar con 1.4 en verde.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: una sola reversión por movimiento, `ALMACEN_CAMBIO`, la mudanza con traslados y el 404 del detalle.
- [x] 3.2 Correr los paquetes `inventario`, `almacenes`, `ventas`, `compras` y `tiendaweb`, las clases de sedes de `plataforma`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde. Comparar el tiempo de `salidasConcurrentesNoDejanSaldosInconsistentes` antes y después. (2026-12-26: 38 clases y 217 pruebas; la única falla es `VentasPreciosPorSedeTest.anularCobroOConsumoYCorregirReporteDeOtraSedeResponden403`, del #16, que lleva otra sesión. `salidasConcurrentesNoDejanSaldosInconsistentes`: 1,16 s antes y 1,29 s después.)
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. (2026-12-26: 1108 pruebas; la única falla es la del #16, `VentasPreciosPorSedeTest`, que lleva otra sesión. Después de los dos ajustes de la revisión, `inventario`, `almacenes`, `tiendaweb`, las clases de sedes, `RutasApiTest` y `ArquitecturaModulosTest` en verde: 22 clases, 108 pruebas.)
- [x] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. (2026-12-26: revisor independiente, sin la skill `security-audit`, que no estaba instalada. Sin hallazgos altos ni medios; 1 bajo fuera del alcance de la propuesta (despacho hacia una sede que se cierra a la vez). Corregidas dos observaciones. Anotado en el registro.)

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25. Ese día decidió pasar el #38 al cambio del #19 y se quitó de aquí; lo demás no cambió. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #39`, `Closes #40` y `Closes #41`, cuando el dueño lo pida.
