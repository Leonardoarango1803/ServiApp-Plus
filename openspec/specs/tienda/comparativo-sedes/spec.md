# tienda/comparativo-sedes Specification

## Purpose

Compara el desempeño de las sedes de una empresa en un rango de fechas con indicadores comunes de ventas, margen, caja, stock y traslados, para que el dueño vea qué local rinde y cuál necesita atención.

## Requirements

### Requirement: Comparativo por sede
Un usuario con VENTAS:REPORTE SHALL consultar `GET /api/v1/sedes/comparativo?desde&hasta` (rango de hasta 366 días, fechas de Lima) con una fila por cada sede a la que tiene acceso y una fila de total. Cada fila SHALL mostrar: ventas totales netas de anulaciones (detalladas y de reportes diarios), número de ventas detalladas y ticket promedio de esas ventas.

#### Scenario: Dos locales en un mes
- **WHEN** el dueño consulta el comparativo de noviembre de una empresa con "CENTRO" y "MIRAFLORES"
- **THEN** obtiene una fila por sede y una fila de total, con ventas, número de ventas y ticket promedio de cada una

#### Scenario: Rango demasiado largo
- **WHEN** se pide un rango de 400 días
- **THEN** recibe 400

### Requirement: Indicadores de margen, caja, stock y traslados
Cada fila del comparativo SHALL mostrar también el margen bruto de las ventas detalladas con costo, la suma de las diferencias de los cierres de caja, el valor del stock actual de sus almacenes al costo promedio y las unidades y el valor de los traslados enviados, recibidos y perdidos en el rango. Un indicador cuyo módulo la empresa no tiene activo SHALL devolverse vacío y marcado como no disponible, sin fallar la consulta.

#### Scenario: Empresa sin caja
- **WHEN** una empresa sin el módulo CAJA consulta el comparativo
- **THEN** las diferencias de caja aparecen como no disponibles y el resto de indicadores se calcula

#### Scenario: Pérdidas en traslados
- **WHEN** en el rango "MIRAFLORES" recibió un traslado con 2 unidades dañadas
- **THEN** la fila de la sede de destino muestra esas 2 unidades y su costo como perdidas en traslados

### Requirement: Alcance del comparativo
El comparativo MUST limitarse a las sedes a las que el usuario tiene acceso y SHALL aceptar `sedeId` repetido para comparar solo algunas. Las sedes inactivas SHALL incluirse solo si tuvieron movimiento en el rango y el usuario tiene acceso a todas las sedes.

#### Scenario: Supervisor de una sede
- **WHEN** un supervisor con acceso solo a "MIRAFLORES" consulta el comparativo
- **THEN** obtiene la fila de "MIRAFLORES" y el total igual a esa fila

### Requirement: Indicadores al costo reservados
El margen bruto, el valor del stock y el valor de los traslados SHALL mostrarse solo con `INVENTARIO:COSTOS`. Sin él, MUST salir vacíos en cada fila y en el total, y la respuesta los nombra en `ocultos`, aparte de los no disponibles. Las unidades trasladadas y los demás indicadores no cambian.

#### Scenario: Encargada de sede
- **WHEN** la encargada, con VENTAS:REPORTE y sin INVENTARIO:COSTOS, consulta el comparativo
- **THEN** recibe ventas, número de ventas, ticket, diferencias de caja y unidades trasladadas, y `ocultos` trae `MARGEN_BRUTO`, `VALOR_STOCK` y `VALOR_TRASLADOS`

#### Scenario: Contadora
- **WHEN** la contadora, con VENTAS:REPORTE e INVENTARIO:COSTOS, consulta el comparativo
- **THEN** recibe todos los indicadores y `ocultos` llega vacío
