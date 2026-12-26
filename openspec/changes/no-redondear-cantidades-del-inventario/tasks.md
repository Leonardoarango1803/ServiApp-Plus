# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Partir de una versión que ya incluya `filtrar-caja-inventario-por-sede`, que toca los mismos servicios. Si aún no tiene commit, no se empieza sin preguntar al dueño.
- [ ] 1.2 Crear `DecimalesInventarioTest` en el paquete `inventario` con los escenarios de `tienda/movimientos-inventario` y una transferencia con `1.2345`. Cada rechazo comprueba el stock antes y después. Verificar que los rechazos fallan con el código actual.
- [ ] 1.3 Agregar a la misma clase un ingreso masivo con tres líneas malas distintas (código inexistente, cantidad y costo): la respuesta trae las tres.
- [ ] 1.4 Agregar a `VentasTest` la venta con `1.2345`, que no deja venta ni pago, y a `DevolucionesTest` una devolución de `0.0004`. Verificar que fallan.
- [ ] 1.5 Agregar a `TrasladosTest` los tres escenarios de `tienda/traslados-sedes`. Verificar que fallan.
- [ ] 1.6 Agregar a `DevolucionesTest` la anulación y la devolución de una venta con costo por unidad 0.8333. Pasan con el código actual y deben seguir pasando (D3).

## 2. Corrección

- [ ] 2.1 Mover `sobranDecimales` y los dos límites a una clase interna de `inventario.servicio`, y usarla en `ingresarCsv` (D4). Verificar con `IngresoCsvTest` sin cambios y en verde.
- [ ] 2.2 `validarCantidades` y `convertir`: cantidad convertida (D2) y costo escrito (D3). Un solo error por campo y línea.
- [ ] 2.3 `ajustar` y `registrarDevolucionVenta`. Verificar con 1.2, 1.3, 1.4 y 1.6 en verde.
- [ ] 2.4 `TrasladosServicio.validarLineas` y la recepción. Verificar con 1.5 en verde.

## 3. Documentación y verificación

- [ ] 3.1 Actualizar `backend/README.md`: la precisión de cantidades y costos en todas las operaciones de inventario, y el error de ventas, devoluciones y traslados.
- [ ] 3.2 Correr los paquetes `inventario`, `ventas`, `compras`, `tiendaweb` y `facturacion`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #34`, cuando el dueño lo pida.
