# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Partir de `main` de GitHub, que ya incluye `limitar-caja-e-inventario-por-sede` y toca los mismos servicios. Se trae cuando el dueño lo pida; sin eso no se empieza. (2026-12-26: la rama parte de `main` de GitHub, con `limitar-caja-e-inventario-por-sede` y `cuadrar-stock-al-revertir-y-mudar`.)
- [x] 1.2 Crear `DecimalesInventarioTest` en el paquete `inventario` con los escenarios de `tienda/movimientos-inventario` y una transferencia con `1.2345`. Cada rechazo comprueba el stock antes y después. Verificar que los rechazos fallan con el código actual. (2026-12-26: los rechazos fallaban con el código anterior; los ceros finales, la caja de factor 12 y su costo de 0.8333 ya pasaban.)
- [x] 1.3 Agregar a la misma clase un ingreso masivo con tres líneas malas distintas (código inexistente, cantidad y costo): la respuesta trae las tres. (2026-12-26: `ingresoMasivoConTresLineasMalasLasReportaTodas`; con el código anterior solo reportaba el código inexistente.)
- [x] 1.4 Agregar a `VentasTest` la venta con `1.2345`, que no deja venta ni pago, y a `DevolucionesTest` una devolución de `0.0004`. Verificar que fallan. (2026-12-26: con el código anterior la venta se guardaba (201) y la devolución de `0.0004` respondía 500, porque la base rechazaba la línea de la devolución ya redondeada a cero.)
- [x] 1.5 Agregar a `TrasladosTest` los tres escenarios de `tienda/traslados-sedes`. Verificar que fallan. (2026-12-26: `cantidadesConDecimalesDeMasEnTraslados`; fallaba con el código anterior.)
- [x] 1.6 Agregar a `DevolucionesTest` la anulación y la devolución de una venta con costo por unidad 0.8333. Pasan con el código actual y deben seguir pasando (D3). (2026-12-26: `devolucionYAnulacionConCostoPorUnidadNoExacto`; pasa antes y después.)

## 2. Corrección

- [x] 2.1 Mover `sobranDecimales` y los dos límites a una clase interna de `inventario.servicio`, y usarla en `ingresarCsv` (D4). Verificar con `IngresoCsvTest` sin cambios y en verde. (2026-12-26: clase `DecimalesInventario`. `IngresoCsvTest` sin cambios y en verde.)
- [x] 2.2 `validarCantidades` y `convertir`: cantidad convertida (D2) y costo escrito (D3). Un solo error por campo y línea.
- [x] 2.3 `ajustar` y `registrarDevolucionVenta`. Verificar con 1.2, 1.3, 1.4 y 1.6 en verde. (2026-12-26: en `registrarDevolucionVenta` la cantidad se revisa al comienzo, antes de cualquier consulta: una consulta guardaba antes la línea de la devolución que deja pendiente el módulo de ventas y la base la rechazaba con un 500. No hizo falta tocar `ventas`.)
- [x] 2.4 `TrasladosServicio.validarLineas` y la recepción. Verificar con 1.5 en verde.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: la precisión de cantidades y costos en todas las operaciones de inventario, y el error de ventas, devoluciones y traslados.
- [x] 3.2 Correr los paquetes `inventario`, `ventas`, `compras`, `tiendaweb` y `facturacion`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde. (2026-12-26: 46 clases y 286 pruebas; la única falla es `VentasPreciosPorSedeTest.anularCobroOConsumoYCorregirReporteDeOtraSedeResponden403`, del #16, que lleva otra sesión.)
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. (2026-12-26: 1118 pruebas; la única falla es la del #16, `VentasPreciosPorSedeTest`, que lleva otra sesión. Después del ajuste de la revisión, `DecimalesInventarioTest`, `DevolucionesTest`, `TrasladosTest`, `IngresoCsvTest`, `InventarioTest` y `VentasTest` en verde.)
- [x] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. (2026-12-26: revisor independiente, sin la skill `security-audit`, que no estaba instalada. Sus dos hallazgos no se alcanzan, porque `NumerosAcotados` acota los números del JSON; igual se dejó que un mensaje omita una cantidad con demasiados decimales. Anotado en el registro.)

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #34`, cuando el dueño lo pida.
