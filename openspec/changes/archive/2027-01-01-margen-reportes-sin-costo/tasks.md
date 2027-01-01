# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Partir de `main` de GitHub con `margen-ventas-sin-costo` ya programado, cuando el dueño pida traerlo. Sin eso no se empieza.
  - 2027-01-01: cumplida. `margen-ventas-sin-costo` y `permiso-costos-y-ganancia` ya están en `main` (62e3a28).
- [x] 1.2 Agregar a `FuentesVentasTest` la línea sin costo y la suma igual a la rentabilidad, a `EjecucionReportesTest` los totales, el grupo sin costo y el porcentaje, y a `DevolucionesTest` la devolución. Verificar que fallan con el código actual.
  - 2027-01-01: 4 pruebas, y fallaron las 4: el costo de la bolsa llegó en 0.0000 en vez de vacío, y las demás por no existir `venta_sin_costo` ni `ventaSinCosto`. La segunda de `FuentesVentasTest` compara con la rentabilidad un costo repartido pequeño (0.0033, que sí es costo) y uno que da 0.0000 (sin costo); tras la revisión de seguridad falló con la vista a 2 decimales y pasa con la regla de 4.
- [x] 1.3 Agregar a `ComparativoSedesTest` los tres escenarios de `tienda/comparativo-sedes`, una venta con cupón, y una venta devuelta por completo que no cuenta en el margen. Verificar que los tres escenarios fallan con el código actual.
  - 2027-01-01: 5 pruebas (los tres escenarios, la sede sin ventas, y el cupón con la venta devuelta) y fallaron las 5. Los tres escenarios, por el margen: 230 en vez de 180, 20 en vez de vacío, y 26 en vez de 18. Las otras dos, solo por no traer `ventaSinCosto`: su margen ya era el correcto. La prueba pasa a heredar de `PruebaTiendaWeb` para entregar un pedido web real.

## 2. Corrección

- [x] 2.1 Migración de empresa con el número que siga: `rpt_ventas_lineas` con costo y margen vacíos y la columna de venta sin costo al final (D2 y D3). Revisar si `EsquemaAnterior` necesita deshacerla.
  - 2027-01-01: `V1_85__rpt_ventas_sin_costo.sql` en el módulo ventas, copiada de V1_59. La parte del costo que, repartida a 4 decimales, da 0.0000 también queda vacía, como en la rentabilidad (corregido tras la revisión de seguridad: antes se comparaba a 2 decimales). `EsquemaAnterior` sube a 1.85 con `HASTA_1_84`, que repone la vista de V1_59 leyéndola de su migración; `HASTA_1_83` y los siguientes la incluyen.
- [x] 2.2 `FuentesReporteVentas`: campo `ventaSinCosto`, "Venta sin costo". Verificar con 1.2 en verde.
  - 2027-01-01: va después de `margen`. Las 4 pruebas de 1.2 pasan.
- [x] 2.3 `ComparativoSedes`: margen por producto de cada venta, sin el envío, y `ventaSinCosto` (D4 y D5). Eliminar `costoMovimientos`. Verificar con 1.3 en verde.
  - 2027-01-01: el filtro por ventas confirmadas pasa a una consulta de los ids no confirmados del rango (`VentaRepositorio.noConfirmadasEntre`), para no cargar otra vez todas las ventas. Un producto cuyo costo de salida es 0 cuenta como sin costo; tras la revisión de seguridad, el costo se resta sin redondear y el margen se redondea una vez a 2 decimales, en cada fila y en el total. Las 5 pruebas de 1.3 pasan.
- [x] 2.4 Si `permiso-costos-y-ganancia` ya está programado, reservar `ventaSinCosto` en la fuente y en el comparativo (D6). Si no, anotarlo en ese cambio.
  - 2027-01-01: ya estaba programado. `ventaSinCosto` se marca con `deCosto()` en la fuente y en el comparativo se vacía con el margen (`MARGEN_BRUTO` en `ocultos` lo cubre). `ReportesCostosTest` y `ComparativoSedesTest.indicadoresAlCostoSegunElPermiso` lo comprueban.
- [x] 2.5 Medir el comparativo de un año con 20 000 ventas, antes y después. Si tarda más del doble, detenerse y revisar D4 con el dueño.
  - 2027-01-01: con una prueba temporal, que no queda en el repositorio: 20 000 ventas de 3 líneas en 365 días, copiadas por SQL con su movimiento y su kárdex, en la base de pruebas. Mediana de 15 llamadas seguidas: antes 401 ms, después 750 ms (1.87 veces). En las últimas llamadas, ya en caliente, la diferencia se acerca al doble: unos 345 ms contra unos 720 ms. Leer las líneas con `lineasVendidas` toma unos 290 ms y `costosDeSalida`, de 1000 en 1000, unos 160 ms. La primera versión, que volvía a cargar todas las ventas para saber cuáles están confirmadas, dio 2.07 veces en una corrida de 7 llamadas; se cambió por la consulta de los ids no confirmados. Queda sin marcar para que el dueño decida si la diferencia es aceptable o se revisa D4.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: `VENTAS_LINEAS`, la fórmula del porcentaje, el comparativo y el envío. Quitar la nota de `margen-ventas-sin-costo` sobre la diferencia entre rentabilidad y reportes. Anotar la venta sin costo en `PROTOTYPE/diseno/10-reportes/DISENO.md`.
  - 2027-01-01: README (comparativo con el margen, el envío y la nota al actualizar; `VENTAS_LINEAS` con las líneas sin costo, la fórmula y los reportes guardados; la nota de la rentabilidad) y el `DISENO.md` de reportes.
- [x] 3.2 Correr los paquetes `reportes`, `ventas`, `inventario` y `simuladores`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
  - 2027-01-01: 48 clases, 316 pruebas, 0 fallos, 0 errores.
  - 2027-01-01: de nuevo tras corregir M1 y B1 de la revisión de seguridad: 48 clases, 316 pruebas, 0 fallos, 0 errores.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
  - 2027-01-01: 1475 pruebas, 2 fallos y 1 omitida. Los dos son de #88, ajenos a este cambio, que fallan cuando se corre el día 1 del mes en Lima: `AlquileresCobrosTest.vencimientosYNetoDelLocal` y `TributosTest.bodegaEnElNrusYPasoAlRmt`. Falta volver a correr la suite otro día para marcarla.
- [x] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #42`, cuando el dueño lo pida.
- 2027-01-01: el dueño aceptó el tiempo del comparativo (1.87 veces en la mediana, unos 0.75 s para un año de 20 000 ventas). La suite completa dio 1475 pruebas y 2 fallas, las dos de #88, que dependen del día 1 del mes y también fallan en `main`.
