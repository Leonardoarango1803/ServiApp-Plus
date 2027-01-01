# tienda/rentabilidad Specification

## Purpose

Muestra cuánto margen bruto deja cada producto y cada categoría en un período, después de descuentos y cupones y con el costo real de lo vendido, para que la tienda sepa qué productos le convienen sin sacar cuentas a mano.

## Requirements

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

### Requirement: Costo de lo vendido
El costo de cada unidad vendida SHALL ser el costo registrado en el kárdex al momento de la salida de la venta, no el costo actual del producto. Cambiar después el costo del producto MUST NOT cambiar la rentabilidad de ventas pasadas.

#### Scenario: Compra posterior más cara
- **WHEN** se vendieron 5 polos con costo de salida 20.00 y después una compra sube el costo promedio a 23.00
- **THEN** la rentabilidad de esa venta sigue mostrando costo 100.00

### Requirement: Prorrateo del cupón
El descuento del cupón de una venta SHALL repartirse entre sus líneas en proporción al importe de cada línea después de su descuento, a 2 decimales. La diferencia de redondeo MUST quedar en la línea de mayor importe, de modo que la suma repartida sea igual al descuento del cupón.

#### Scenario: Cupón entre dos líneas
- **WHEN** una venta tiene un polo con importe neto 68.00, una gorra con 32.00 y un cupón de 10.00
- **THEN** al polo le corresponden 6.80 y a la gorra 3.20

#### Scenario: Redondeo
- **WHEN** una venta tiene tres líneas de 10.00 cada una y un cupón de 10.00
- **THEN** dos líneas reciben 3.33, una recibe 3.34 y la suma es 10.00

### Requirement: Rentabilidad por categoría y ranking
La rentabilidad SHALL poder agruparse por producto o por categoría directa del producto, y ordenarse por margen, venta neta, unidades o margen sobre la venta, de mayor a menor. Cada fila MUST mostrar su posición y su participación en el margen total. La respuesta MUST incluir los totales del rango.

#### Scenario: Agrupado por categoría
- **WHEN** se agrupa por categoría un rango con polos (margen 100.00) y gorras (margen 50.00) en categorías distintas
- **THEN** la respuesta lista Polos en la posición 1 con participación 66.67 % y Gorras en la posición 2 con 33.33 %, y el margen total es 150.00

#### Scenario: Productos sin categoría
- **WHEN** se agrupa por categoría y se vendió un producto sin categoría
- **THEN** ese producto cuenta en una fila "Sin categoría"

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

### Requirement: Ventas sin costo en la rentabilidad
El margen de cada fila y del total SHALL sumar solo las líneas vendidas con costo. El margen sobre la venta SHALL calcularse contra la venta neta con costo. Unidades, descuentos y venta MUST sumar todas las líneas. Cada fila y el total MUST mostrar las unidades y la venta neta sin costo. Si nada de una fila tiene costo, su costo, su margen, sus porcentajes y su participación MUST quedar vacíos, y al ordenar por margen o por margen sobre la venta MUST ir al final.

#### Scenario: Un producto sin costo
- **WHEN** en el rango se vendieron 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo
- **THEN** el total muestra venta neta 450.00, costo 220.00, margen 180.00, margen sobre la venta 45.00 y venta neta sin costo 50.00

#### Scenario: Orden por margen
- **WHEN** se ordena por margen un rango con bolsas sin costo y un polo vendido por debajo de su costo
- **THEN** el polo sale primero con su margen negativo, y las bolsas al final con el margen vacío

#### Scenario: Descarga con ventas sin costo
- **WHEN** se descarga en CSV esa rentabilidad
- **THEN** las bolsas salen con el margen vacío y su importe en la columna "Venta sin costo"
