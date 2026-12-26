# Proposal

## Why

En los reportes personalizados y en el comparativo de sedes, una venta sin costo cuenta como si hubiera costado cero. Todo su importe pasa a ser ganancia y nada lo avisa (issue #42). Es el mismo error que `margen-ventas-sin-costo` corrige en campañas y rentabilidad. Si no se corrige también aquí, la misma venta mostraría una ganancia distinta en cada pantalla.

Al revisarlo apareció otro caso: el comparativo cuenta como ganancia el cargo de envío de los pedidos web, y la rentabilidad no.

## What Changes

- **Líneas vendidas (`VENTAS_LINEAS`):** el costo y el margen de una línea sin costo quedan vacíos. También en las filas de devolución.
- **Campo nuevo "Venta sin costo"** (`ventaSinCosto`) en esa fuente, para ver cuánto falta y calcular bien los porcentajes.
- **Comparativo de sedes:** el margen suma solo lo vendido con costo. Cada sede y el total muestran además la venta sin costo.
- **El margen del comparativo deja de incluir el cargo de envío**, igual que la rentabilidad.
- **BREAKING:** `costo` y `margen` de `VENTAS_LINEAS` y `margenBruto` del comparativo pueden llegar vacíos donde hoy traen un número. En los reportes guardados, un promedio de margen ya no cuenta esas líneas, y un filtro "costo igual a 0" ya no las encuentra: se usa "vacío".

Fuera de alcance:
- estimar el costo que falta o corregir el de ventas pasadas;
- cambiar los reportes ya guardados;
- descontar las devoluciones en el margen del comparativo, que hoy no se hace y está documentado;
- quién puede ver costos y ganancia, que va en `permiso-costos-y-ganancia`;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/fuentes-reporte`: costo y margen vacíos en las líneas sin costo, y campo de venta sin costo.
- `tienda/comparativo-sedes`: margen de cada sede con ventas sin costo y sin el cargo de envío.

## Impact

- Módulo `ventas`: `ComparativoSedes`, `FuentesReporteVentas` y una migración de empresa que reemplaza la vista `rpt_ventas_lineas`. No cambia datos.
- `InventarioResumen.costoMovimientos` queda sin uso y se elimina, con su implementación en `inventario`.
- El motor de reportes no cambia. Sin rutas, permisos ni dependencias nuevas.
- Se programa después de `margen-ventas-sin-costo`, que fija la regla. Comparte campos con `permiso-costos-y-ganancia`: el que se programe segundo ajusta los suyos.
- Documentación: `backend/README.md` y `PROTOTYPE/diseno/10-reportes/DISENO.md`.
