## ADDED Requirements

### Requirement: Campos de costo
Los campos que muestran o permiten calcular un costo o una ganancia SHALL estar disponibles solo con `INVENTARIO:COSTOS`, además del permiso de la fuente:
- `VENTAS_LINEAS`: costo y margen;
- `STOCK`: costo promedio y valor al costo;
- `KARDEX`: costo unitario, importe y costo promedio.

Sin ese permiso MUST NOT aparecer en el catálogo de fuentes. Las fuentes de compras siguen solo con COMPRAS:VER.

#### Scenario: Catálogo de la encargada
- **WHEN** una usuaria con REPORTES:VER, VENTAS:VER e INVENTARIO:VER, sin INVENTARIO:COSTOS, consulta las fuentes
- **THEN** `VENTAS_LINEAS` no muestra `costo` ni `margen`, `STOCK` no muestra `costoPromedio` ni `valorCosto`, y las dos conservan sus demás campos

#### Scenario: Catálogo de la contadora
- **WHEN** la contadora, con VENTAS:VER e INVENTARIO:COSTOS, consulta las fuentes
- **THEN** `VENTAS_LINEAS` muestra `costo` y `margen`

#### Scenario: Plan sin reportes
- **WHEN** una empresa con el plan Básico revisa los permisos que puede dar a un rol
- **THEN** `INVENTARIO:COSTOS` está entre ellos
