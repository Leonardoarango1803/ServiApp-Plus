## MODIFIED Requirements

### Requirement: Rentabilidad por producto
Un usuario con SIMULADORES:VER o INVENTARIO:COSTOS SHALL consultar, para un rango de fechas, sede y categoría opcionales, por cada producto vendido: unidades, venta bruta, descuentos de línea, cupón prorrateado, venta neta, costo de lo vendido, margen, margen sobre la venta y margen sobre el costo. Solo cuentan las ventas detalladas no anuladas. Una categoría incluye sus subcategorías. Los gastos fijos no se incluyen.

#### Scenario: Polo con promoción y cupón
- **WHEN** en el rango se vendieron 10 polos de 40.00 con 60.00 de descuentos de línea y 20.00 de cupón prorrateado, y su costo de salida fue 22.00 por unidad
- **THEN** el polo muestra unidades 10, venta bruta 400.00, venta neta 320.00, costo 220.00, margen 100.00, margen sobre la venta 31.25 y margen sobre el costo 45.45

#### Scenario: Venta anulada
- **WHEN** una de esas ventas se anula
- **THEN** sus unidades, montos y costo dejan de contar en la rentabilidad

#### Scenario: Rango sin ventas
- **WHEN** se consulta un rango sin ventas detalladas
- **THEN** la respuesta no tiene productos y los totales son 0

### Requirement: Exportación de la rentabilidad
Un usuario con SIMULADORES:VER o INVENTARIO:COSTOS SHALL descargar la rentabilidad, con los mismos filtros, en Excel (`.xlsx`) o CSV. El archivo MUST tener una fila de encabezado, una fila por producto o categoría y una fila de totales. Los montos van como números, no como texto. El CSV usa UTF-8 con BOM, coma como separador y punto decimal.

#### Scenario: Descarga en CSV
- **WHEN** se descarga en CSV la rentabilidad de un rango con dos productos
- **THEN** el archivo tiene el encabezado, dos filas de productos y la fila de totales

#### Scenario: Formato no soportado
- **WHEN** se pide la rentabilidad en formato PDF
- **THEN** el sistema responde con un error de validación en formato

### Requirement: Acceso a la rentabilidad
Las consultas de este módulo SHALL requerir el módulo SIMULADORES activo para la empresa. Sin él MUST responder 403. SIMULADORES:VER o INVENTARIO:COSTOS permiten consultar y exportar la rentabilidad. INVENTARIO:COSTOS MUST NOT dar acceso a los simuladores ni a los escenarios.

#### Scenario: Módulo inactivo
- **WHEN** la empresa desactiva SIMULADORES y consulta la rentabilidad
- **THEN** el sistema responde 403

#### Scenario: Usuario sin permiso
- **WHEN** un usuario sin SIMULADORES:VER ni INVENTARIO:COSTOS consulta la rentabilidad
- **THEN** el sistema responde 403

#### Scenario: Contadora sin simuladores
- **WHEN** la contadora, con INVENTARIO:COSTOS y sin SIMULADORES:VER, consulta la rentabilidad y luego los escenarios
- **THEN** recibe la rentabilidad, y los escenarios responden 403
