# Proposal

## Why

Al simular una campaña con productos con costo y sin costo, toda la venta de los que no tienen costo cuenta como ganancia. El margen sale inflado sin aviso, y con él se decide si la campaña conviene (issue #24). La simulación de una promoción ya los deja fuera del total.

## What Changes

- El margen de una campaña suma solo los productos con costo: en el total, por promoción y por canal, antes y con la campaña. Las unidades, el descuento y la venta siguen sumando todos.
- Cada producto del resultado agrega `sinCosto`, igual que en la simulación de una promoción.
- Al comparar con lo real una campaña que tiene productos sin costo, el margen por promoción y por canal queda vacío, como ya queda en el total. Hoy muestra el estimado inflado, sin lo real.

Fuera de alcance:
- el margen por canal de una promoción que agota su cupo, que tiene un error parecido y va en su propio issue;
- recalcular los escenarios de campaña ya guardados;
- los resultados reales de una campaña (`ResultadosCampanaServicio`), que toman como costo cero una venta sin costo de salida y necesitan su propia revisión;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/simuladores`: qué productos suman en el margen de una campaña.
- `tienda/escenarios-simulacion`: margen al comparar una campaña con productos sin costo.

## Impact

- Módulo `simuladores`: `SimuladorCampana` y `EscenariosServicio.compararCampana`.
- La respuesta suma un campo por producto. Sin rutas, permisos, migraciones ni dependencias nuevas.
- Documentación: `backend/README.md` y `PROTOTYPE/diseno/14-simuladores/DISENO.md`.
