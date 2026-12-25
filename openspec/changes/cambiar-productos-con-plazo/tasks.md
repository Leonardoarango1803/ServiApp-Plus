# Tasks

## 1. Antes de programar

- [ ] 1.1 Confirmar con el contador los comprobantes de un cambio (D9). Si la respuesta es otra, ajustar D9 y su requisito, y volver a pedir aprobación.

## 2. Pruebas primero

- [ ] 2.1 Crear `CambiosProductoTest` en `app/src/test/java/pe/gestion/ventas`, con un caso por escenario de `tienda/cambios-producto` y de los requisitos modificados de `tienda/ventas`. Incluir dos cambios a la vez de la misma unidad y que un rechazo no mueva nada. Verificar que fallan antes de implementar.
- [ ] 2.2 Crear `CambiosComprobanteTest` en `app/src/test/java/pe/gestion/facturacion`, con los escenarios de "Comprobantes de un cambio". Verificar que fallan.

## 3. Datos

- [ ] 3.1 Migración en la base de control con `PLAZO_CAMBIO_DIAS`, `CATEGORIAS_SIN_CAMBIO` y el medio `CAMBIO`. Rechazar ese medio en ventas, cobros y reportes declarados.
- [ ] 3.2 Migración en la base de cada empresa con las columnas de D1 y las vistas de D8. Verificar que una empresa nueva y una con ventas y devoluciones migran.

## 4. Operación

- [ ] 4.1 Reglas de plazo, categoría y productos que no se cambian (D5 y D6).
- [ ] 4.2 Cálculo de la diferencia y ruta de cálculo previo (D2).
- [ ] 4.3 Ruta del cambio: devolución y venta unidas, pagos, deuda, permiso, falla y auditoría (D1, D3, D4 y D7).
- [ ] 4.4 Rechazar la anulación de una venta con cambios (D10) y buscar la deuda de la primera venta al devolver (D3).
- [ ] 4.5 Resumen, ventas por hora, comparativo, reportes y contador del plan (D8). Verificar con `CambiosProductoTest` en verde.
- [ ] 4.6 Comprobantes según D9. Verificar con `CambiosComprobanteTest` en verde.

## 5. Documentación y verificación

- [ ] 5.1 Actualizar `backend/README.md`: las dos rutas, las dos reglas y los códigos de error. Quitar lo resuelto de los `DISENO.md` de `04-ventas-y-caja` y `12-ajustes`.
- [ ] 5.2 Correr las pruebas del área: las de 2.1 y 2.2, `VentasTest`, `DevolucionesTest`, `VentasComprobanteTest`, `VentasPorHoraTest`, `ComparativoSedesTest`, `CuentasPorCobrarTest`, `VentasPromocionesTest`, `NotasCreditoTest`, `EmisionVentaTest`, `FuentesVentasTest`, `CuentasDineroTest`, `ParametrosTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 5.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 5.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. No se programa hasta tener la respuesta del contador (tarea 1.1).
- Archivar con sincronización de specs y hacer el commit con `Closes #26`, si `permisos-ventas-y-aviso-deuda` ya está archivado, cuando el dueño lo pida.
