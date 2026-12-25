## ADDED Requirements

### Requirement: Indicadores al costo reservados
El margen bruto, el valor del stock y el valor de los traslados SHALL mostrarse solo con `INVENTARIO:COSTOS`. Sin él, MUST salir vacíos en cada fila y en el total, y la respuesta los nombra en `ocultos`, aparte de los no disponibles. Las unidades trasladadas y los demás indicadores no cambian.

#### Scenario: Encargada de sede
- **WHEN** la encargada, con VENTAS:REPORTE y sin INVENTARIO:COSTOS, consulta el comparativo
- **THEN** recibe ventas, número de ventas, ticket, diferencias de caja y unidades trasladadas, y `ocultos` trae `MARGEN_BRUTO`, `VALOR_STOCK` y `VALOR_TRASLADOS`

#### Scenario: Contadora
- **WHEN** la contadora, con VENTAS:REPORTE e INVENTARIO:COSTOS, consulta el comparativo
- **THEN** recibe todos los indicadores y `ocultos` llega vacío
