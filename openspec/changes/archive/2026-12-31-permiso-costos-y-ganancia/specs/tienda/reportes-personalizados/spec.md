## ADDED Requirements

### Requirement: Reportes con costos sin el permiso
Para quien no tiene `INVENTARIO:COSTOS`, un reporte guardado MUST ejecutarse sin sus columnas de costo, sin las columnas calculadas que las usan y sin los filtros, órdenes y series del gráfico sobre ellas. Los totales y subtotales tampoco los traen. La respuesta SHALL indicarlo con `costosOcultos`. El reporte guardado no cambia.

#### Scenario: Ventas y margen por categoría
- **WHEN** la encargada, sin INVENTARIO:COSTOS, ejecuta un reporte con categoría, venta neta, margen y el cálculo `margen / ventaNeta * 100`, ordenado por margen
- **THEN** recibe solo categoría y venta neta, ordenadas por categoría, con `costosOcultos` en verdadero

#### Scenario: Gráfico con dos series
- **WHEN** ese reporte tiene un gráfico con las series venta neta y margen
- **THEN** el gráfico trae solo la serie venta neta

#### Scenario: Misma consulta con el permiso
- **WHEN** la contadora, con INVENTARIO:COSTOS, ejecuta el mismo reporte
- **THEN** recibe las cuatro columnas y `costosOcultos` en falso

### Requirement: Reportes que solo tratan de costos
Un reporte que sin los costos se queda sin columnas, o que agrupa por un campo de costo, MUST tratarse como el de una fuente sin permiso para quien no tiene `INVENTARIO:COSTOS`: no aparece en su lista, y abrirlo, ejecutarlo o descargarlo responde 403.

#### Scenario: Valor del stock
- **WHEN** existe un reporte de `STOCK` con una sola columna, valor al costo, y la encargada lista los reportes
- **THEN** ese reporte no aparece, y ejecutarlo por su id responde 403

### Requirement: Uso de costos al armar reportes
Sin `INVENTARIO:COSTOS`, el sistema MUST responder 403 `COSTOS_NO_PERMITIDOS`, sin ejecutar ni guardar nada, al:
- guardar o previsualizar un diseño con un campo de costo;
- ejecutar o descargar con un filtro adicional sobre un campo de costo;
- cambiar, duplicar o eliminar un reporte que usa campos de costo.

#### Scenario: Filtro adicional por margen
- **WHEN** la encargada ejecuta un reporte de `VENTAS_LINEAS` con el filtro adicional margen `MAYOR` 10
- **THEN** el sistema responde 403 `COSTOS_NO_PERMITIDOS`

#### Scenario: Cambiar un reporte con costos
- **WHEN** un usuario con REPORTES:DISENAR y sin INVENTARIO:COSTOS cambia el nombre de un reporte que tiene la columna margen
- **THEN** el sistema responde 403 `COSTOS_NO_PERMITIDOS` y el reporte conserva su nombre y su diseño

#### Scenario: Detalle del reporte
- **WHEN** ese usuario abre el detalle del reporte
- **THEN** el diseño llega sin la columna margen y con `costosOcultos` en verdadero
