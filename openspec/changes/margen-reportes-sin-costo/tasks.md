# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Partir de `main` de GitHub con `margen-ventas-sin-costo` ya programado, cuando el dueño pida traerlo. Sin eso no se empieza.
- [ ] 1.2 Agregar a `FuentesVentasTest` la línea sin costo y la suma igual a la rentabilidad, a `EjecucionReportesTest` los totales, el grupo sin costo y el porcentaje, y a `DevolucionesTest` la devolución. Verificar que fallan con el código actual.
- [ ] 1.3 Agregar a `ComparativoSedesTest` los tres escenarios de `tienda/comparativo-sedes`, una venta con cupón, y una venta devuelta por completo que no cuenta en el margen. Verificar que los tres escenarios fallan con el código actual.

## 2. Corrección

- [ ] 2.1 Migración de empresa con el número que siga: `rpt_ventas_lineas` con costo y margen vacíos y la columna de venta sin costo al final (D2 y D3). Revisar si `EsquemaAnterior` necesita deshacerla.
- [ ] 2.2 `FuentesReporteVentas`: campo `ventaSinCosto`, "Venta sin costo". Verificar con 1.2 en verde.
- [ ] 2.3 `ComparativoSedes`: margen por producto de cada venta, sin el envío, y `ventaSinCosto` (D4 y D5). Eliminar `costoMovimientos`. Verificar con 1.3 en verde.
- [ ] 2.4 Si `permiso-costos-y-ganancia` ya está programado, reservar `ventaSinCosto` en la fuente y en el comparativo (D6). Si no, anotarlo en ese cambio.
- [ ] 2.5 Medir el comparativo de un año con 20 000 ventas, antes y después. Si tarda más del doble, detenerse y revisar D4 con el dueño.

## 3. Documentación y verificación

- [ ] 3.1 Actualizar `backend/README.md`: `VENTAS_LINEAS`, la fórmula del porcentaje, el comparativo y el envío. Quitar la nota de `margen-ventas-sin-costo` sobre la diferencia entre rentabilidad y reportes. Anotar la venta sin costo en `PROTOTYPE/diseno/10-reportes/DISENO.md`.
- [ ] 3.2 Correr los paquetes `reportes`, `ventas`, `inventario` y `simuladores`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #42`, cuando el dueño lo pida.
