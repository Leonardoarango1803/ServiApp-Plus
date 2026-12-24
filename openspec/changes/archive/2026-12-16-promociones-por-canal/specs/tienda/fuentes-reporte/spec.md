# Spec Delta

## ADDED Requirements

### Requirement: Canal y campaña en las fuentes de ventas
Las fuentes `VENTAS_LINEAS` y `VENTAS` SHALL incluir el canal de la venta. `VENTAS_LINEAS` SHALL incluir la campaña de la promoción o del cupón aplicado, si la hay. Ambos campos MUST poder usarse para filtrar y agrupar.

#### Scenario: Ventas de la campaña por canal
- **WHEN** se agrupa `VENTAS_LINEAS` por canal con el filtro de la campaña "DIA-MADRE-2027"
- **THEN** el reporte muestra la venta neta de la campaña por canal
