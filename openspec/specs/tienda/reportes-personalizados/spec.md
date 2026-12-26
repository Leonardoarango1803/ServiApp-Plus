# tienda/reportes-personalizados Specification

## Purpose

Permite a la tienda diseñar sus propios reportes sobre una fuente de datos: qué columnas ver, qué filtrar, cómo ordenar, agrupar y totalizar, qué calcular y qué graficar. Los reportes se guardan para volver a ejecutarlos con datos al día.

## Requirements

### Requirement: Guardar un reporte
Un usuario con REPORTES:DISENAR SHALL guardar un reporte con nombre (hasta 120 caracteres), descripción opcional, una fuente y su diseño. El nombre MUST ser único en la empresa, sin distinguir mayúsculas; si se repite, el sistema responde 409 `REPORTE_DUPLICADO`. Un diseño no válido MUST rechazarse con un error de validación que indique el elemento que falla.

#### Scenario: Guardar ventas por categoría
- **WHEN** se guarda "Ventas por categoría" sobre `VENTAS_LINEAS` con las columnas categoría y venta neta, agrupado por categoría
- **THEN** el reporte queda guardado con su fuente, su diseño, el usuario y la fecha

#### Scenario: Nombre repetido
- **WHEN** se guarda otro reporte llamado "ventas POR categoría"
- **THEN** el sistema responde 409 `REPORTE_DUPLICADO`

#### Scenario: Campo que no existe
- **WHEN** se guarda un reporte con la columna `talla` en `VENTAS_LINEAS`
- **THEN** el sistema responde con un error de validación que nombra la columna `talla`

### Requirement: Reportes de la empresa
Los reportes SHALL ser de la empresa: todo usuario con REPORTES:VER SHALL listar y ejecutar los reportes cuyas fuentes puede usar; los demás no aparecen en su lista. REPORTES:DISENAR SHALL editar, duplicar y eliminar reportes. Un duplicado toma el nombre del original con " (copia)".

#### Scenario: Usuario solo con ver
- **WHEN** un usuario con REPORTES:VER y sin REPORTES:DISENAR edita un reporte
- **THEN** el sistema responde 403

#### Scenario: Reporte de una fuente sin permiso
- **WHEN** existe un reporte sobre `CAJA_MOVIMIENTOS` y un usuario sin CAJA:VER lista los reportes
- **THEN** ese reporte no aparece en su lista

#### Scenario: Duplicar
- **WHEN** se duplica "Ventas por categoría"
- **THEN** existe "Ventas por categoría (copia)" con el mismo diseño

### Requirement: Columnas
Un reporte SHALL tener de 1 a 30 columnas. Cada columna es un campo de la fuente o una columna calculada, con una etiqueta opcional de hasta 60 caracteres, y se muestran en el orden indicado.

#### Scenario: Columnas renombradas
- **WHEN** un reporte de `STOCK` tiene las columnas producto con etiqueta "Artículo" y cantidad
- **THEN** el resultado tiene dos columnas, "Artículo" y "Cantidad", en ese orden

### Requirement: Filtros
Un reporte SHALL tener hasta 20 filtros, que se cumplen todos a la vez. Operadores: `IGUAL`, `DISTINTO`, `EN_LISTA`, `VACIO` y `NO_VACIO` para todos los tipos; `CONTIENE` y `EMPIEZA` para texto; `MAYOR`, `MAYOR_IGUAL`, `MENOR`, `MENOR_IGUAL` y `ENTRE` para números y fechas. Un operador que no corresponde al tipo, o un valor que no es de ese tipo, MUST rechazarse con un error de validación.

#### Scenario: Categorías y monto mínimo
- **WHEN** un reporte de `VENTAS_LINEAS` filtra categoría `EN_LISTA` [Polos, Gorras] y venta neta `MAYOR` 100
- **THEN** el resultado solo tiene líneas de polos o gorras con venta neta mayor a 100.00

#### Scenario: Operador que no corresponde
- **WHEN** un filtro usa `CONTIENE` sobre venta neta
- **THEN** el sistema responde con un error de validación en ese filtro

### Requirement: Fechas relativas
Un filtro de fecha SHALL aceptar un período relativo, que se calcula en cada ejecución con la fecha de hoy en Lima: `HOY`, `AYER`, `ULTIMOS_N_DIAS` (incluye hoy), `SEMANA_ACTUAL` y `SEMANA_ANTERIOR` (de lunes a domingo), `MES_ACTUAL`, `MES_ANTERIOR` y `ANIO_ACTUAL`. Los períodos actuales terminan hoy.

#### Scenario: Mes anterior
- **WHEN** hoy es 2027-07-20 y un reporte filtra la fecha con `MES_ANTERIOR`
- **THEN** el reporte usa del 2027-06-01 al 2027-06-30

#### Scenario: Últimos 7 días
- **WHEN** hoy es 2027-07-20 y un reporte filtra con `ULTIMOS_N_DIAS` 7
- **THEN** el reporte usa del 2027-07-14 al 2027-07-20

### Requirement: Orden
Un reporte SHALL ordenarse por hasta 3 columnas, cada una ascendente o descendente. Sin orden indicado, se ordena por la primera columna ascendente. Los valores vacíos van al final.

#### Scenario: Más vendidos primero
- **WHEN** un reporte agrupado por producto se ordena por la suma de cantidad descendente
- **THEN** el producto con más unidades vendidas aparece primero

### Requirement: Agrupación con subtotales
Un reporte SHALL agruparse por una o dos columnas. Una columna de fecha SHALL poder agruparse por día, semana, mes o año. Las demás columnas MUST llevar un agregado: `SUMA` y `PROMEDIO` para números, y `CONTEO`, `MINIMO` y `MAXIMO` para cualquier tipo. El resultado trae una fila por grupo, subtotales del primer nivel cuando hay dos y el total general.

#### Scenario: Ventas por sede y categoría
- **WHEN** la sede Centro vendió 300.00 en polos y 100.00 en gorras, la sede Norte 200.00 en polos, y el reporte agrupa por sede y categoría sumando la venta neta
- **THEN** el resultado tiene Centro-Polos 300.00, Centro-Gorras 100.00 y subtotal Centro 400.00, Norte-Polos 200.00 y subtotal Norte 200.00, y total general 600.00

#### Scenario: Ventas por mes
- **WHEN** un reporte agrupa la fecha por mes y suma la venta neta de junio y julio
- **THEN** el resultado tiene una fila para 2027-06 y otra para 2027-07

#### Scenario: Columna sin agregado
- **WHEN** un reporte agrupado tiene la columna producto sin agregado y no agrupa por ella
- **THEN** el sistema responde con un error de validación en esa columna

### Requirement: Totales sin agrupar
En un reporte sin agrupación, cada columna SHALL poder indicar un total (`SUMA`, `PROMEDIO`, `CONTEO`, `MINIMO` o `MAXIMO`) que se calcula sobre todas las filas que cumplen los filtros, no solo las de la página.

#### Scenario: Total de una lista larga
- **WHEN** un reporte sin agrupar de 250 líneas suma la venta neta y se pide la primera página de 100
- **THEN** la respuesta trae 100 filas y el total de venta neta de las 250

### Requirement: Columnas calculadas
Una columna calculada SHALL tener una fórmula de hasta 300 caracteres con números, `+`, `-`, `*`, `/`, paréntesis y códigos de otras columnas numéricas no calculadas del reporte. El resultado se redondea a 2 decimales y una división entre 0 queda vacía. En un reporte agrupado, la fórmula se calcula con los valores agregados del grupo. Una fórmula no válida MUST rechazarse con un error de validación.

#### Scenario: Margen porcentual
- **WHEN** un reporte agrupado por producto suma margen y venta neta y calcula `margen / ventaNeta * 100`, y el polo tiene margen 100.00 y venta neta 320.00
- **THEN** la columna calculada del polo vale 31.25

#### Scenario: Fórmula con texto
- **WHEN** una fórmula usa la columna producto
- **THEN** el sistema responde con un error de validación en la fórmula

### Requirement: Gráfico
Un reporte agrupado SHALL poder guardar un gráfico de tipo `BARRAS`, `LINEAS` o `TORTA`. Sus categorías salen de la primera columna de agrupación y sus series, de 1 a 3 columnas numéricas agregadas (`TORTA`, solo 1). La ejecución devuelve las categorías y los valores de cada serie en el orden del reporte, hasta 50 categorías, e indica si hubo más. Un gráfico en un reporte sin agrupar MUST rechazarse con un error de validación.

#### Scenario: Barras de ventas por mes
- **WHEN** un reporte agrupado por mes con la suma de venta neta tiene un gráfico de barras y se ejecuta
- **THEN** la respuesta trae las categorías 2027-06 y 2027-07 y una serie "Venta neta" con sus montos

### Requirement: Ejecución
Un usuario con REPORTES:VER SHALL ejecutar un reporte guardado y recibir sus columnas (etiqueta y tipo), filas, subtotales y totales. Puede pasar filtros adicionales: un filtro sobre un campo que el reporte ya filtra reemplaza los del reporte para ese campo, y los demás se suman. Un reporte sin agrupar se pagina (por defecto 100 filas, hasta 500) e informa el total de filas.

#### Scenario: Otro rango de fechas
- **WHEN** un reporte guardado con fecha `MES_ACTUAL` se ejecuta con el filtro adicional fecha `ENTRE` 2027-01-01 y 2027-03-31
- **THEN** el resultado usa solo el primer trimestre y el reporte guardado no cambia

### Requirement: Vista previa
Un usuario con REPORTES:DISENAR SHALL ejecutar una fuente y un diseño sin guardarlos, con las mismas validaciones y el mismo resultado que un reporte guardado.

#### Scenario: Probar antes de guardar
- **WHEN** se previsualiza un diseño de `KARDEX` agrupado por motivo
- **THEN** la respuesta trae el resultado y no se crea ningún reporte

### Requirement: Límites de la ejecución
Un reporte agrupado con más de 5000 grupos MUST responder 422 `REPORTE_DEMASIADO_GRANDE`. Una consulta que tarda más de 30 segundos MUST cancelarse y responder 422 `REPORTE_TIEMPO_AGOTADO`. En ambos casos el sistema sigue atendiendo con normalidad.

#### Scenario: Demasiados grupos
- **WHEN** un reporte agrupa por fecha y hora de venta y resultan 8000 grupos
- **THEN** el sistema responde 422 `REPORTE_DEMASIADO_GRANDE` con la cantidad de grupos

### Requirement: Acceso a los reportes
Los reportes SHALL requerir el módulo REPORTES activo. Sin el módulo o sin el permiso, el sistema MUST responder 403.

#### Scenario: Módulo inactivo
- **WHEN** la empresa desactiva REPORTES y un usuario lista los reportes
- **THEN** el sistema responde 403

### Requirement: Números acotados en los filtros
El valor de un filtro sobre un campo decimal, de dinero o entero SHALL respetar el límite común de los números: hasta 30 dígitos significativos, escala entre −30 y 30 y hasta 100 caracteres, venga como número o como texto. Un valor fuera del límite MUST rechazarse con un error de validación en ese filtro, sin ejecutar la consulta.

#### Scenario: Monto mínimo con exponente enorme
- **WHEN** un reporte de `VENTAS_LINEAS` filtra la venta neta `MAYOR` `"1E+999999999"`
- **THEN** el sistema responde 400 `VALIDACION` en ese filtro y no ejecuta el reporte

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

### Requirement: Ejecuciones a la vez
Cada usuario SHALL tener hasta 2 reportes corriendo a la vez, y cada empresa hasta 4, contando ejecuciones, vistas previas y exportaciones. Una exportación SHALL ocupar su lugar hasta terminar de generar el archivo. Una ejecución más MUST responder 429 `DEMASIADAS_SOLICITUDES` con `Retry-After`, sin consultar la base. Los dos topes se configuran por propiedades.

#### Scenario: Tercera ejecución del mismo usuario
- **WHEN** un usuario tiene 2 reportes corriendo y pide exportar un tercero
- **THEN** el sistema responde 429 `DEMASIADAS_SOLICITUDES` con `Retry-After`

#### Scenario: Ejecución al terminar otra
- **WHEN** uno de esos 2 reportes termina, también con error, y el usuario vuelve a pedir el tercero
- **THEN** el sistema lo ejecuta

#### Scenario: Exportación con la empresa en su tope
- **WHEN** la empresa tiene 4 reportes corriendo y un usuario pide una exportación
- **THEN** el sistema responde 429 `DEMASIADAS_SOLICITUDES`, y al soltarse un lugar la exportación se genera y lo suelta al terminar
