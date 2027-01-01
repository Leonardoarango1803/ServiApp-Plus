# tienda/exportacion-reportes Specification

## Purpose

Permite llevarse un reporte personalizado fuera del sistema, en Excel o CSV para seguir trabajándolo y en PDF para imprimirlo o enviarlo, con los mismos filtros, agrupaciones y totales que se ven en pantalla.

## Requirements

### Requirement: Descarga de un reporte
Un usuario con REPORTES:VER SHALL descargar un reporte guardado en `xlsx`, `csv` o `pdf`, con los mismos filtros adicionales que acepta la ejecución. El archivo MUST tener todas las filas que cumplen los filtros, sin paginar. Su nombre es el del reporte con la fecha de hoy. Cualquier otro formato MUST rechazarse con un error de validación en formato.

#### Scenario: Formato desconocido
- **WHEN** se pide un reporte en formato `docx`
- **THEN** el sistema responde con un error de validación en formato

### Requirement: Contenido del archivo
El archivo SHALL tener una fila de encabezado con las etiquetas de las columnas y luego las filas del reporte. En un reporte agrupado, después de cada grupo del primer nivel va su fila de subtotal "Subtotal <grupo>" y al final la fila "Total". En uno sin agrupar, va la fila "Total" si alguna columna tiene total.

#### Scenario: Excel agrupado
- **WHEN** se descarga en Excel el reporte de ventas por sede y categoría con dos sedes y tres combinaciones
- **THEN** la hoja tiene el encabezado, las tres filas, las filas "Subtotal Centro" y "Subtotal Norte" y la fila "Total"

### Requirement: Excel y CSV
En Excel, los montos y cantidades SHALL ser números, las fechas valores de fecha y los textos celdas de texto, nunca fórmulas. El CSV SHALL usar UTF-8 con BOM, coma como separador, punto decimal y fechas `AAAA-MM-DD`. En el CSV, una celda de texto que empieza con `=`, `+`, `-`, `@`, tabulación o retorno de carro MUST escribirse con un apóstrofo (`'`) delante. Los montos, cantidades y fechas MUST escribirse sin cambios.

#### Scenario: Monto en el CSV
- **WHEN** una fila tiene venta neta 1234.50 y fecha 2027-07-20
- **THEN** el CSV muestra `1234.50` y `2027-07-20`

#### Scenario: Texto con una fórmula en el CSV
- **WHEN** un reporte de clientes tiene un cliente llamado `+51 PAGAR` y se descarga en CSV
- **THEN** la celda aparece como `'+51 PAGAR`

#### Scenario: Monto negativo en el CSV
- **WHEN** una fila tiene un saldo de -120.00
- **THEN** el CSV muestra `-120.00` sin apóstrofo

#### Scenario: Texto con una fórmula en Excel
- **WHEN** ese mismo reporte se descarga en Excel
- **THEN** la celda del cliente es una celda de texto con el valor `+51 PAGAR` y no una fórmula

### Requirement: PDF
El PDF SHALL mostrar el nombre del reporte, los filtros aplicados con las fechas relativas ya resueltas, la fecha y hora de generación y la tabla con encabezado repetido en cada página. Usa hoja A4 vertical hasta 6 columnas y horizontal con más, y numera las páginas como "Página n de m". El texto que no entra en su columna se recorta con "…". Los montos van alineados a la derecha con 2 decimales.

#### Scenario: Reporte de varias páginas
- **WHEN** se descarga en PDF un reporte sin agrupar de 120 filas
- **THEN** el PDF tiene varias páginas, cada una con el encabezado de la tabla y "Página n de m", y la última termina con la fila "Total"

#### Scenario: Tildes y eñes
- **WHEN** un reporte tiene la categoría "Niños" y el producto "Pantalón"
- **THEN** el PDF muestra "Niños" y "Pantalón" con sus tildes y eñe

### Requirement: Límite de la descarga
Una descarga de más de 50 000 filas MUST responder 422 `REPORTE_DEMASIADO_GRANDE` con la cantidad de filas, para que el usuario agregue filtros o agrupe.

#### Scenario: Kárdex de varios años
- **WHEN** se descarga sin filtros un kárdex de 80 000 registros
- **THEN** el sistema responde 422 `REPORTE_DEMASIADO_GRANDE` con 80000 filas

### Requirement: Descarga sin costos
La descarga de quien no tiene `INVENTARIO:COSTOS` MUST tener las mismas columnas, filtros y totales que ve en pantalla, sin costos ni ganancia, en los tres formatos. El PDF SHALL indicar "Sin costos ni ganancia" junto a los filtros.

#### Scenario: Excel de la encargada
- **WHEN** la encargada descarga en Excel un reporte con categoría, venta neta y margen
- **THEN** la hoja tiene solo categoría y venta neta, también en la fila "Total"

#### Scenario: PDF de la encargada
- **WHEN** la encargada descarga el mismo reporte en PDF
- **THEN** el PDF no muestra el margen e indica "Sin costos ni ganancia"
