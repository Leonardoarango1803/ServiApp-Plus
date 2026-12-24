# Design

## Context

- Cada módulo es dueño de sus tablas en la base de la empresa. Los demás módulos solo usan su API pública: el paquete raíz o un contrato en `compartido.api`, y `ArquitecturaModulosTest` lo verifica.
- Ya hay un patrón para que un módulo recoja datos de varios módulos sin depender de ellos: `FuenteVencimientos` en `compartido.api`, que cada módulo implementa y notificaciones recibe con `ObjectProvider`, más `AccesoModulo.activo(...)`.
- La exportación sin librerías ya existe en `tienda/simuladores` (`Tabla`, `Csv`, `Xlsx`, `Exportacion`).
- No hay librerías de PDF en el repositorio local y se trabaja sin conexión (`mvn -o`).
- Las ventas guardan la hora en `TIMESTAMPTZ`; el resto, fechas `DATE`. El costo de lo vendido está en el kárdex (salidas con `costo_unitario`), y el cupón de la venta se prorratea entre líneas como en simuladores.

## Goals / Non-Goals

**Goals:**
- Un motor genérico de reportes que no conoce las tablas: solo conoce la descripción de cada fuente.
- Que filtrar, agrupar y totalizar ocurra en PostgreSQL, en una sola consulta por ejecución, para que los rangos largos sean rápidos.
- Que ningún texto del usuario llegue al SQL: solo códigos de campos ya validados y valores como parámetros.

**Non-Goals:**
- Combinar dos fuentes en un mismo reporte.
- Envío programado de reportes, reportes privados o compartidos por rol.
- Dibujar el gráfico en el servidor, o incluirlo en el Excel o el PDF.
- El nombre del usuario que vendió: los usuarios viven en la base de control.

## Decisions

### D1. Módulo y permisos
- **Módulo Maven `tienda/reportes`.** Paquete `pe.gestion.reportes`, con los subpaquetes `datos`, `consulta`, `servicio` y `web`. Depende solo de `compartido`.
- **Migración de control `V1_12__reportes.sql`.**
  - Módulo `REPORTES`, sin dependencias, porque cada fuente exige su propio módulo.
  - Permisos `REPORTES:VER` y `REPORTES:DISENAR`.
  - Planes PRUEBA (…0001) y PRO (…0003).

### D2. Contrato `FuenteReporte` y vistas `rpt_*`
En `compartido.api`:

```java
interface FuenteReporte {
  record Campo(String codigo, String etiqueta, String tipo, String columna, List<String> valores) {}
  String codigo(); String nombre(); String grupo(); String modulo(); String permiso();
  String vista(); String campoFecha(); List<Campo> campos();
  record Simple(...) implements FuenteReporte {}  // fuente de valores fijos, publicada como @Bean
}
```

`campoFecha` es nulo en una fuente que es una foto del momento (`STOCK`).

- **Las vistas.** Cada módulo publica sus fuentes como vistas de solo lectura `rpt_<fuente>` en una migración propia, con una clase `@Configuration` cuyos `@Bean` describen sus campos:
  - `tienda/ventas`: `V1_27__rpt_ventas.sql`, con `rpt_ventas_lineas`, `rpt_ventas`, `rpt_ventas_pagos`, `rpt_cuentas_cobrar` y `rpt_cobros`;
  - `tienda/inventario`: `V1_28`, con `rpt_stock` y `rpt_kardex`;
  - `tienda/compras`: `V1_29`, con `rpt_compras_lineas` y `rpt_cuentas_pagar`;
  - `tienda/caja`: `V1_30`, con `rpt_caja_movimientos` y `rpt_cierres_caja`;
  - `tienda/finanzas`: `V1_31`, con `rpt_gastos`.
- **Por qué vistas.** La vista es el contrato de lectura del módulo dueño, y el motor solo ve las columnas que el módulo decide publicar.
  - Una vista puede unir tablas de los módulos de los que ese módulo ya depende en Java, como producto, categoría, sede o kárdex. Las uniones quedan dentro del dueño.
  - El motor nunca escribe un nombre de tabla.
- **Alternativa descartada: que cada módulo entregue sus filas en Java** (`List<Map>`). Habría que traer todo a memoria para filtrar y agrupar. Con rangos de un año y el kárdex completo, eso no escala.
- **Alternativa descartada: que el motor consulte las tablas directamente.** Rompe la regla de módulos y acopla el motor a cada cambio de esquema.

### D3. Cálculos dentro de las vistas
- **`rpt_ventas_lineas`.**
  - Fecha: `(fecha_hora AT TIME ZONE 'America/Lima')::date`.
  - Excluye las ventas `ANULADA`.
  - Bruto: `round(cantidad × precio, 2)`. Neto: bruto − descuento − cupón prorrateado.
  - Cupón prorrateado:
    1. base de cada línea: `round(cupón × neto de la línea / neto de la venta, 2)`;
    2. el residuo (cupón − suma de bases) se suma a la línea de mayor neto, con `row_number()` sobre `neto DESC, id`;
    3. con neto de la venta ≤ 0, todo queda en 0.

    Es el mismo algoritmo que `Prorrateo`.
  - Costo: el costo de salida del movimiento de la venta para el producto (la suma de −cantidad × `costo_unitario` en el kárdex), repartido entre las líneas de ese producto según la cantidad, como en `HistorialVentas`.
- **`rpt_ventas_pagos`.** Une `venta_pago` de las ventas no anuladas (origen `DETALLADA`) con `reporte_diario_pago` (origen `REPORTE_DIARIO`).
- **Estados y días de atraso.**
  - Días de atraso: `greatest(0, current_date_lima − vencimiento)` mientras quede saldo.
  - Estado de un gasto: `OMITIDA` si fue omitida; `PAGADA` si pagado ≥ monto; `VENCIDA` si venció; si no, `PENDIENTE`.
  - "Hoy en Lima" se calcula en la vista con `(now() AT TIME ZONE 'America/Lima')::date`.
- **Prueba de consistencia.** La suma de `rpt_ventas_lineas` debe dar lo mismo que `GET /simuladores/rentabilidad` en el mismo rango.

### D4. Catálogo y acceso
- **`CatalogoFuentes`** recibe `ObjectProvider<FuenteReporte>`. Una fuente es usable si `AccesoModulo.activo(fuente.modulo())` y el usuario tiene `fuente.permiso()`.
- Usarla sin cumplirlo responde `AccessDeniedException` (403).
- **`GET /fuentes`** devuelve código, nombre, grupo, campo de fecha y campos. La columna SQL del campo nunca se expone.
- **Arranque.** Se verifica que los códigos de fuente sean únicos y que cada `Campo.columna` sea un identificador simple (`[a-z_]+`). Si falla, la aplicación no arranca.

### D5. Diseño del reporte (`definicion` JSONB)

```json
{"columnas": [{"codigo": "categoria", "etiqueta": "Categoría"},
              {"codigo": "fecha", "periodo": "MES"},
              {"codigo": "ventaNeta", "agregado": "SUMA"},
              {"codigo": "margen", "agregado": "SUMA"},
              {"codigo": "margenPct", "formula": "margen / ventaNeta * 100", "etiqueta": "Margen %"}],
 "filtros": [{"campo": "fecha", "operador": "RELATIVO", "relativo": "MES_ANTERIOR"},
             {"campo": "categoria", "operador": "EN_LISTA", "valores": ["Polos", "Gorras"]}],
 "agrupar": ["categoria", "fecha"],
 "orden": [{"columna": "ventaNeta", "direccion": "DESC"}],
 "grafico": {"tipo": "BARRAS", "series": ["ventaNeta"]}}
```

- **Total sin agrupar.** Una columna de un reporte sin agrupar puede llevar `total` (`SUMA`, `PROMEDIO`, `CONTEO`, `MINIMO` o `MAXIMO`), que se calcula sobre todas las filas que cumplen los filtros.
- **Códigos de columna.** Cada columna se identifica por su código: el campo de la fuente o, en una calculada, un código nuevo único.
- **Filtros.** Un filtro con período relativo usa el operador `RELATIVO` con `relativo` y, para `ULTIMOS_N_DIAS`, `dias` (de 1 a 3660). Los filtros se guardan sin resolver: la fecha se resuelve en cada ejecución.
- **Agrupación.** `periodo` (`DIA` | `SEMANA` | `MES` | `ANIO`) solo vale en una columna de fecha agrupada. Las etiquetas son `AAAA-MM-DD`, `AAAA-Wnn` (semana ISO), `AAAA-MM` y `AAAA`.
- **Validación.** `ValidadorDefinicion` es puro y devuelve el primer error como `ErrorNegocio.validacion` con la ruta del elemento, por ejemplo `columnas[2].codigo` o `filtros[0].operador`. Valida:
  - columnas y códigos únicos;
  - tipos y operadores, y valores convertibles al tipo del campo;
  - límites: 30 columnas, 20 filtros, 2 niveles de agrupación, 3 órdenes, 300 caracteres de fórmula y 60 de etiqueta;
  - agregados (`SUMA` y `PROMEDIO` solo en números) y que toda columna no agrupada tenga uno si hay agrupación;
  - fórmulas;
  - el gráfico: requiere agrupación, sus series son columnas numéricas agregadas y `TORTA` lleva una sola.

### D6. Fórmulas
- **`Formula`.** Un parser de descenso recursivo, puro, para `expr := term (('+'|'-') term)*`, `term := factor (('*'|'/') factor)*` y `factor := número | código | '(' expr ')' | '-' factor`. Produce un árbol.
- **Referencias.** Un código debe ser una columna numérica no calculada del reporte, así no hay ciclos.
- **Traducción a SQL.** El árbol se traduce a SQL con las expresiones de las columnas referidas:
  - sin agrupar, la columna de la vista;
  - agrupado, su agregado (`SUM(...)`).

  Cada división se escribe `a / NULLIF(b, 0)` y el total se redondea con `round(...::numeric, 2)`. Los números se emiten como literales validados por el parser.
- **Alternativa descartada: evaluar las fórmulas en Java sobre las filas.** No permitiría ordenar ni totalizar por una calculada en la base, y obligaría a cargar todo.

### D7. Armado de la consulta
`ConstructorConsulta` es puro: recibe la fuente, la definición, los filtros resueltos y la paginación, y devuelve el SQL y sus parámetros con nombre.
- **Sin agrupar.**
  - Datos: `SELECT <cols> FROM <vista> WHERE <filtros> ORDER BY <orden> NULLS LAST LIMIT :tamano OFFSET :desde`.
  - Conteo: `SELECT count(*) ...`.
  - Totales: `SELECT <agregados de total> ...`.

  Son tres consultas sobre la misma vista y los mismos filtros.
- **Agrupado.** Una consulta con `GROUP BY ROLLUP (g1[, g2])`:
  - `GROUPING()` marca las filas de subtotal y total;
  - el orden deja cada subtotal tras su grupo y el total al final;
  - el orden del usuario se aplica dentro de cada nivel; con dos niveles, ordenar por una columna agregada ordena los grupos del primer nivel por el valor de su subtotal (una función de ventana sobre las filas de subtotal).

  Antes se cuentan los grupos de detalle (`count(*)` sobre un `GROUP BY` sin `ROLLUP`): con más de 5000 responde 422 `REPORTE_DEMASIADO_GRANDE` con la cantidad, sin traer las filas.
- **Período de fecha.** `date_trunc('month', fecha)` y los equivalentes. La etiqueta se arma en Java.
- **Filtros.**
  - Los valores van siempre como parámetros posicionales (`?`) convertidos al tipo del campo; la consulta corre por JDBC sobre la conexión de la sesión de Hibernate de la empresa.
  - `EN_LISTA` usa `= ANY(?)` con un arreglo del tipo del campo.
  - `CONTIENE` y `EMPIEZA` usan `ILIKE` con `%` y `_` escapados.
  - Los períodos relativos se resuelven con `Fechas.hoy()` en `FechasRelativas`, que es puro, y se vuelven un `BETWEEN`.
- **Filtros adicionales al ejecutar.** Reemplazan a los guardados sobre el mismo campo.
- **Identificadores.** Solo salen de `Campo.columna` (ya validado) y de alias generados `c0`, `c1`, …

### D8. Ejecución segura
- **Transacción.** `@Transactional(readOnly = true)` con `SET LOCAL statement_timeout` (30 s) antes de consultar. Los límites (`reportes.max-grupos`, `reportes.tiempo-maximo-ms`, `reportes.max-filas-exportacion`) viven en `LimitesReportes`, que las pruebas bajan. Un `QueryTimeoutException` o el SQLState `57014` se responde con 422 `REPORTE_TIEMPO_AGOTADO`.
- **Paginación.** Sin agrupar: `pagina` desde 0 y `tamano` de 1 a 500, por defecto 100. Se devuelven `totalFilas` y `totalPaginas`.
- **Resultado.**
  - `columnas` con `{codigo, etiqueta, tipo}`;
  - `filas` como `{nivel: DETALLE|SUBTOTAL|TOTAL, valores: [...]}`;
  - `totales`;
  - `grafico` con `{tipo, categorias, series: [{nombre, valores}], truncado}`, tomado de las filas de detalle del primer nivel. Si hay dos niveles, se usan los subtotales del primer nivel.

### D9. Persistencia y API
- **Tabla `reporte`** (`V1_26__reportes.sql` en `tienda/reportes`):
  - `id`, `nombre` (con índice único sobre `lower(nombre)`), `descripcion`, `fuente`, `definicion` JSONB;
  - auditoría.

| Ruta | Permiso |
|---|---|
| `GET /api/v1/reportes/fuentes` | VER |
| `GET /api/v1/reportes` (solo los de fuentes usables), `GET /{id}` | VER |
| `POST /api/v1/reportes`, `PUT /{id}`, `DELETE /{id}`, `POST /{id}/duplicado` | DISENAR |
| `POST /api/v1/reportes/vista-previa` `{fuente, definicion, pagina, tamano}` | DISENAR |
| `POST /api/v1/reportes/{id}/ejecucion` `{filtros, pagina, tamano}` | VER |
| `POST /api/v1/reportes/{id}/exportacion?formato=xlsx\|csv\|pdf` `{filtros}` | VER |

Ejecutar es un `POST` porque los filtros adicionales son estructurados.

### D10. Exportación compartida y PDF
- **Paquete compartido.** `Tabla`, `Csv`, `Xlsx` y `Exportacion` pasan a `pe.gestion.compartido.exportacion`. Simuladores cambia solo sus imports.
- **`Tabla` amplía su forma.**
  - Gana tipos por columna, para escribir fechas en Excel como número de serie con un estilo de fecha mínimo (`styles.xml` con `numFmtId=14`).
  - Gana filas marcadas como subtotal o total.
  - Gana un encabezado con título y líneas de filtros para el PDF.
- **Exportación de un reporte.** Cuenta primero las filas: si pasan de 50 000, responde 422 `REPORTE_DEMASIADO_GRANDE` con el conteo; si no, las trae todas sin paginar.
- **`Pdf`, escrito a mano (PDF 1.4).**
  - Objetos: catálogo, páginas, una página por bloque de filas, fuentes Type1 estándar `Helvetica` y `Helvetica-Bold` con `WinAnsiEncoding` (cubre á, é, í, ó, ú, ñ, ¿, ¡ y "…"), streams de contenido sin compresión y tabla `xref`.
  - Anchos de columna: según la medida de Helvetica (tabla AFM de anchos embebida como arreglo de 256 enteros) y el contenido, recortando con "…".
  - Página: A4 vertical (595×842) hasta 6 columnas y horizontal (842×595) desde 7, con letra de 8 puntos.
  - Primero se paginan las filas para conocer el total `m` y luego se escribe "Página n de m".
- **Alternativa descartada: OpenPDF o PDFBox.** Exigiría descargar dependencias y agregar varios MB para tablas de texto simples.

## Risks / Trade-offs

- [Una vista con uniones y ventanas puede ser lenta con años de ventas] → Índices existentes por fecha de venta. Los filtros de fecha se escriben sobre columnas que PostgreSQL puede empujar dentro de la vista. Tiempo máximo de 30 s y límites de grupos y filas.
- [Las vistas duplican reglas que también están en Java (prorrateo y costo)] → Una prueba compara `rpt_ventas_lineas` con la rentabilidad. Cada regla queda documentada junto a su vista.
- [Cambiar una tabla obliga a recrear su vista] → Cada vista vive en el módulo dueño. Una migración futura que toque la tabla hace `CREATE OR REPLACE VIEW` en el mismo módulo.
- [El PDF escrito a mano no soporta caracteres fuera de WinAnsi, como emojis o chino] → Esos caracteres se reemplazan por "?". Es un límite documentado.
- [Diseños guardados que quedan inválidos si una fuente quita un campo] → Al ejecutar se valida de nuevo y responde un error de validación que nombra el campo, sin romper la lista.

## Migration Plan

1. Control `V1_12__reportes.sql`: el módulo, los permisos y los planes.
2. Empresa:
   - `V1_26__reportes.sql`: la tabla `reporte`;
   - `V1_27` a `V1_31`: las vistas de ventas, inventario, compras, caja y finanzas.
3. `EsquemaAnterior.SIN_REPORTES` borra las vistas, la tabla y las versiones 1.26 a 1.31. Las pruebas de migración pasan a esperar la versión 1.31.
4. Mover la exportación a `compartido` sin cambiar el comportamiento de simuladores; sus pruebas deben seguir pasando.
