# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `CostosInventarioTest` en `app/src/test/java/pe/gestion/inventario`, con un caso por escenario nuevo de las tres specs.
- [x] 1.2 Agregar un recorrido de todas las respuestas de catálogo e inventario con un rol que puede operar y no ve costos. Ninguna debe traer `costo`, `margen`, `margenPorcentaje`, `MARGEN_NEGATIVO`, `costoUnitario`, `costoPromedio`, `costoDiferencia` ni `costoTotal`. Incluir la carga por CSV y la repetición con la misma clave.
- [x] 1.3 Verificar que fallan antes de implementar.

## 2. Implementación

- [x] 2.1 `Costos.visiblesEnFicha()` (D1).
- [x] 2.2 Vistas de producto y de modelo (D2 a D4). Verificar el caso de quien pone precios.
- [x] 2.3 Vistas de movimiento, kárdex, traslado y pérdida (D2, D3, D5). Verificar que el costo anotado se guarda y se promedia.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: qué cubre el permiso, qué queda fuera y el aviso para los roles existentes. En `PROTOTYPE/diseno/05-productos-y-almacen/DISENO.md`, quitar "Costo visible" de lo que falta y la frase sobre la consulta de traslados.
- [x] 3.2 Correr los paquetes `catalogo` e `inventario`, más `ProductosSinPrecioTest`, `VariantesTest`, `TrasladosTest`, `PreciosTest`, `RecepcionesTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Adaptar las que esperan costos con un rol limitado.
- [x] 3.3 Regenerar el contrato del frontend y comprobar que no cambia.
- [x] 3.4 Correr la suite completa. Debe terminar con 0 fallos.
- [x] 3.5 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- El dueño aprobó el 2026-12-31 las dos reglas: quien pone precios ve el costo en la ficha, y el almacenero anota el costo de un ingreso sin verlo después. Aprobó después la propuesta. Programado el 2026-12-31.
- Archivar con sincronización de specs y hacer el commit con `Closes #76`, cuando el dueño lo pida.
