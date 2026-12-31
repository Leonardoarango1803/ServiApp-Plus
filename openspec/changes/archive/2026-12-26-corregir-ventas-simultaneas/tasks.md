# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Crear `VentasSimultaneasTest`, con la ayuda `mientras` de `VentasDeOtraSedeTest` movida a `PruebaCaja` como `aLaVez`. Caso: editar un cliente durante un cobro.
- [x] 1.2 Agregar a la misma clase los aportes al reporte: dos consumos con el reporte ya creado, dos sin reporte, un cierre de caja y una corrección durante un consumo.
- [x] 1.3 Agregar los cruces de orden: venta a cuenta con devolución, y venta en efectivo con anulación y con devolución, del mismo cliente, caja y producto.
- [x] 1.4 Crear `CargosSimultaneosTest`: anular un consumo, y una venta por planilla, mientras se confirma el periodo que los descuenta; y anular un periodo mientras se confirma otro con el mismo cargo.
- [x] 1.5 Verificar que cada caso falla con el código actual. Si alguno no falla, revisar la prueba o quitar ese caso de la propuesta y avisar al dueño. Resultado: 11 de las 12 pruebas fallan con el código anterior. La otra, confirmar un periodo mientras se anula el consumo, ya funcionaba y queda para que no se rompa.

## 2. Corrección

- [x] 2.1 Cliente bloqueado al editar (D1) y sin la resta de ventas sin documento (D2). Verificar con 1.1 en verde y `CuentasPorCobrarTest`.
- [x] 2.2 Reporte del día bloqueado por sede y fecha (D4). Verificar con 1.2 en verde.
- [x] 2.3 Mismo orden en `anular` y `devolver` (D5). Verificar con 1.3 en verde.
- [x] 2.4 Cargo bloqueado al anularlo y al anular un periodo (D1 y D3). Verificar con 1.4 en verde.
- [x] 2.5 Correr las dos clases nuevas diez veces seguidas sin fallos. Resultado: 10 de 10, repartidas en 3 copias del árbol.

## 3. Documentación y verificación

- [x] 3.1 Escribir en `backend/README.md` el orden de bloqueos y qué pasa cuando dos operaciones coinciden.
- [x] 3.2 Correr las pruebas de `ventas`, `caja`, `personal`, `planilla`, `tiendaweb` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1092 pruebas en 208 clases, 0 fallos y 1 omitida, repartidas en 3 copias del árbol.
- [x] 3.4 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: sin hallazgos abiertos de este cambio.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-26, sin cambios.
- Archivar con sincronización de specs y hacer el commit con `Closes #50`, cuando el dueño lo pida.
