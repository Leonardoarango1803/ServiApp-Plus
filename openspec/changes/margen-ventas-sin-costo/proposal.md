# Proposal

## Why

Una venta sin costo cuenta como si hubiera costado cero. Todo su importe pasa a ser ganancia, y nada lo avisa. Ocurre en los resultados reales de una campaña, en la rentabilidad y al comparar un escenario con lo vendido (issue #32). También ocurre al simular una promoción que agota su cupo, en el margen por canal (issue #33).

Pasa cuando se vende un producto que todavía no tiene costo, por ejemplo uno que ingresó sin indicarlo. Con ese margen se decide si una campaña conviene. La simulación de campañas ya se corrigió en #24.

## What Changes

- **Resultados de una campaña:** el margen suma solo lo vendido con costo, en total, por canal y en el período base. La respuesta agrega cuántas unidades y qué venta quedaron sin costo, y qué productos son.
- **Rentabilidad:** la misma regla por producto, por categoría y en el total. El margen sobre la venta se calcula contra la venta con costo. El archivo descargado agrega la columna "Venta sin costo".
- **Comparación de un escenario con lo real:** si parte de lo vendido no tiene costo, el margen real y su desviación quedan vacíos en esa fila y en el total, y la respuesta lo marca. Lo estimado se sigue viendo.
- **Simulación de una promoción con cupo agotado:** el margen por canal se ajusta producto por producto, como ya se hace en el total.
- **BREAKING:** `costo` y `margen` pueden llegar vacíos en los resultados de una campaña y en la rentabilidad, si nada de lo vendido tiene costo. Hoy siempre traen un número.

Fuera de alcance:
- estimar el costo que falta o corregir el de ventas pasadas;
- recalcular los escenarios ya guardados;
- el margen de la fuente `VENTAS_LINEAS` de los reportes personalizados y el del comparativo de sedes, que tienen el mismo error. Se calculan en otro módulo y necesitan su propio cambio;
- quién puede ver costos y ganancia, que va en `permiso-costos-y-ganancia`;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/campanas`: margen real de una campaña con ventas sin costo.
- `tienda/rentabilidad`: margen, porcentajes y orden cuando hay ventas sin costo.
- `tienda/escenarios-simulacion`: margen real de una comparación con ventas sin costo.
- `tienda/simuladores`: margen por canal de una promoción que agota su cupo.

## Impact

- Módulo `precios`: `ResultadosCampanaServicio`.
- Módulo `simuladores`: `HistorialVentas`, `Rentabilidad`, `RentabilidadServicio`, `EscenariosServicio`, `SimuladorPromocion` y `SimulacionServicio`.
- Sin migraciones, rutas, permisos ni dependencias nuevas. Las respuestas suman campos.
- Se programa sobre `margen-de-campana-sin-costo` (#24), que ya está en `main` de GitHub, y después de `filtrar-ventas-precios-por-sede`, que está aquí sin guardar y cambia `ResultadosCampanaServicio`, `HistorialVentas` y `SimulacionServicio`.
- Documentación: `backend/README.md`, y los `DISENO.md` de precios, simuladores y reportes si mencionan estos márgenes.
