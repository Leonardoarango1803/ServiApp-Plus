# Proposal

## Why

El dueño decidió el 2026-12-25 que los costos y la ganancia de los reportes los ven quien administra y la contadora, y la encargada de sede no (issue #30). Hoy el comparativo de sedes entrega el margen a cualquiera con `VENTAS:REPORTE`, y los reportes personalizados entregan costos y márgenes a quien puede ver la fuente. La contadora, en cambio, necesita entrar a Simuladores para ver la ganancia.

## What Changes

- **Permiso nuevo `INVENTARIO:COSTOS`**, "Ver costos y ganancia". Cuelga de `INVENTARIO` porque Ventas y las demás fuentes con costos dependen de ese módulo: así sirve en todos los planes, también en el Básico. El rol de administración lo recibe solo.
- **BREAKING:** los demás roles dejan de ver costos y ganancia en los reportes hasta que se les dé el permiso. Hay que dárselo a la contadora.
- **Comparativo de sedes:** sin el permiso no llegan el margen, el valor de la mercadería ni el valor de los traslados. Las unidades trasladadas sí.
- **Reportes guardados:** sin el permiso se ejecutan y descargan sin las columnas de costo y ganancia, ni los filtros, orden, series del gráfico y cálculos que las usan. La respuesta avisa con `costosOcultos`.
- **Un reporte que solo trata de costos**, o que agrupa por uno, no aparece en la lista y abrirlo da 403.
- **Armar reportes:** sin el permiso, esos campos no están en el catálogo de fuentes y usarlos da 403 `COSTOS_NO_PERMITIDOS`. Tampoco se puede cambiar, duplicar ni eliminar un reporte que los tiene, para no perder columnas que la persona no ve.
- **Ganancia:** la rentabilidad y su descarga se abren con `INVENTARIO:COSTOS` o con `SIMULADORES:VER`. Sigue pidiendo el módulo SIMULADORES activo.

Fuera de alcance:
- los costos que reciben las consultas de productos, kárdex y traslados con `INVENTARIO:VER`: necesitan su propio cambio, que usará este mismo permiso;
- las fuentes de compras: quien tiene `COMPRAS:VER` ya ve lo que se pagó;
- los simuladores, los precios y los resultados de campañas, que siguen con sus permisos.

## Capabilities

### New Capabilities

### Modified Capabilities
- `tienda/fuentes-reporte`: campos de costo reservados al permiso nuevo.
- `tienda/reportes-personalizados`: reportes con costos para quien no tiene el permiso.
- `tienda/exportacion-reportes`: descargas sin costos.
- `tienda/comparativo-sedes`: indicadores al costo reservados al permiso nuevo.
- `tienda/rentabilidad`: acceso con el permiso nuevo.

## Impact

- `compartido/api/FuenteReporte`: marca de costo en los campos. `ventas/FuentesReporteVentas` e `inventario/FuentesReporteInventario` marcan los suyos.
- `reportes`: `CatalogoFuentes`, `ReportesServicio`, `EjecucionReportes`, `TablaReporte` y `ValidadorDefinicion`.
- `ventas/ComparativoSedes` y `simuladores/RentabilidadController`.
- API: `costosOcultos` en la ejecución, la vista previa y el detalle de un reporte, y `ocultos` en el comparativo. Sin rutas nuevas.
- Una migración de control con el permiso. Sin migración de empresa.
- `backend/README.md`, `PROTOTYPE/diseno/10-reportes` y `PROTOTYPE/diseno/12-ajustes`.
