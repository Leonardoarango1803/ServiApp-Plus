## ADDED Requirements

### Requirement: Descarga sin costos
La descarga de quien no tiene `INVENTARIO:COSTOS` MUST tener las mismas columnas, filtros y totales que ve en pantalla, sin costos ni ganancia, en los tres formatos. El PDF SHALL indicar "Sin costos ni ganancia" junto a los filtros.

#### Scenario: Excel de la encargada
- **WHEN** la encargada descarga en Excel un reporte con categoría, venta neta y margen
- **THEN** la hoja tiene solo categoría y venta neta, también en la fila "Total"

#### Scenario: PDF de la encargada
- **WHEN** la encargada descarga el mismo reporte en PDF
- **THEN** el PDF no muestra el margen e indica "Sin costos ni ganancia"
