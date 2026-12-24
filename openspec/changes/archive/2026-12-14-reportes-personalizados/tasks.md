# Tasks

## 1. Módulo, contrato y exportación compartida

- [x] 1.1 Crear el módulo Maven `tienda/reportes` (que solo depende de `compartido`) y agregarlo a `app`. Agregar:
  - `Modulos.REPORTES` y el paquete de datos a `ConfiguracionPersistencia`;
  - la migración de control `V1_12__reportes.sql`, con el módulo, los permisos `REPORTES:VER` y `REPORTES:DISENAR` y los planes PRUEBA y PRO (D1);
  - la migración de empresa `V1_26__reportes.sql` con la tabla `reporte` (D9).

  Agregar también `EsquemaAnterior.SIN_REPORTES` y actualizar las pruebas de migración. Verificar con `ArquitecturaModulosTest`, con las pruebas de migración y con una prueba de que una empresa nueva tiene el módulo y sus permisos.
- [x] 1.2 Agregar el contrato `FuenteReporte` en `compartido.api` y `CatalogoFuentes`, con la verificación de arranque y el filtro por módulo activo y permiso (D2 y D4). Verificar con una prueba unitaria de la verificación de arranque (código repetido o columna no válida) usando fuentes de prueba.
- [x] 1.3 Mover `Tabla`, `Csv`, `Xlsx` y `Exportacion` a `pe.gestion.compartido.exportacion` (D10). Ampliar `Tabla` con:
  - tipos por columna, con fechas en Excel como fecha (con `styles.xml`);
  - filas de subtotal y total;
  - título y líneas de filtros.

  Verificar que las pruebas de simuladores (`RentabilidadCalculoTest`, `RentabilidadTest`, `EscenariosTest`) siguen pasando, y que una prueba nueva lee una fecha del `.xlsx` como número con estilo de fecha.

## 2. Fuentes de datos

- [x] 2.1 Publicar en ventas `V1_27__rpt_ventas.sql`, con las vistas y las clases de `VENTAS_LINEAS`, `VENTAS`, `VENTAS_PAGOS`, `CUENTAS_POR_COBRAR` y `COBROS`, incluido el prorrateo del cupón y el costo del kárdex (D3). Verificar con pruebas de integración:
  - "Campos de las líneas vendidas";
  - "Polo con promoción y cupón", comparando con `GET /simuladores/rentabilidad`, más "Venta anulada";
  - "Ventas del día por medio de pago";
  - "Venta cerca de medianoche";
  - "Dos empresas".
- [x] 2.2 Publicar en inventario `V1_28__rpt_inventario.sql`, con `STOCK` y `KARDEX`. Verificar con "Stock valorizado" y "Salida en el kárdex".
- [x] 2.3 Publicar en compras `V1_29__rpt_compras.sql`, con `COMPRAS_LINEAS` y `CUENTAS_POR_PAGAR`. Verificar con "Deuda vencida" y con que una compra anulada no aparece en las líneas.
- [x] 2.4 Publicar en caja `V1_30__rpt_caja.sql`, con `CAJA_MOVIMIENTOS` y `CIERRES_CAJA`, y en finanzas `V1_31__rpt_gastos.sql`, con `GASTOS`. Verificar con "Egresos por naturaleza" y "Gasto vencido".
- [x] 2.5 Exponer `GET /api/v1/reportes/fuentes`. Verificar con "Usuario sin permiso de compras" y con que la columna SQL de los campos no se expone.

## 3. Motor de reportes

- [x] 3.1 Implementar las piezas puras de D5–D7. Verificar con pruebas unitarias con fechas fijas de:
  - `FechasRelativas`: "Mes anterior", "Últimos 7 días", semanas de lunes a domingo y año actual;
  - `Formula`: precedencia, paréntesis, signo negativo, división entre 0 a `NULLIF`, errores de sintaxis con su posición y referencias no válidas;
  - `ValidadorDefinicion`: "Campo que no existe", "Operador que no corresponde", "Columna sin agregado", "Fórmula con texto", gráfico sin agrupar y límites;
  - `ConstructorConsulta`: SQL y parámetros sin agrupar, con `ROLLUP`, con período de fecha y con filtros adicionales que reemplazan; ningún valor del usuario aparece en el texto SQL.
- [x] 3.2 Implementar el CRUD de reportes con nombre único, duplicado y la lista filtrada por fuentes usables (D9). Verificar con "Guardar ventas por categoría", "Nombre repetido", "Usuario solo con ver", "Reporte de una fuente sin permiso" y "Duplicar".
- [x] 3.3 Implementar la ejecución y la vista previa (D8): paginación, totales sin agrupar, subtotales con `ROLLUP`, columnas calculadas, gráfico, filtros adicionales, límite de grupos y tiempo máximo. Verificar con pruebas de integración de:
  - "Columnas renombradas", "Categorías y monto mínimo" y "Más vendidos primero";
  - "Ventas por sede y categoría" y "Ventas por mes";
  - "Total de una lista larga" y "Margen porcentual";
  - "Barras de ventas por mes", "Otro rango de fechas" y "Probar antes de guardar";
  - "Demasiados grupos", con el límite bajado para la prueba;
  - "Módulo inactivo" (de fuentes y de reportes);
  - el tiempo agotado, con una vista de prueba que llama a `pg_sleep` y el tiempo máximo bajado para la prueba.

## 4. Exportación

- [x] 4.1 Implementar la tabla de exportación de un reporte (encabezado, filas, subtotales y total) y los formatos Excel y CSV, con el límite de 50 000 filas. Verificar con "Formato desconocido", "Excel agrupado", "Monto en el CSV" y "Kárdex de varios años", con el límite bajado para la prueba.
- [x] 4.2 Implementar `Pdf` escrito a mano (D10). Verificar con:
  - pruebas unitarias que leen el PDF generado: estructura y `xref` válidas, A4 vertical u horizontal según las columnas, "Página n de m", encabezado repetido, recorte con "…" y "Niños" y "Pantalón" en WinAnsi;
  - una prueba de integración de "Reporte de varias páginas".

## 5. Extremo a extremo, documentación y suite

- [x] 5.1 Escribir una prueba de extremo a extremo de una tienda que, en orden:
  - arma y guarda "Ventas por categoría del mes" con margen % y gráfico de barras;
  - lo ejecuta con el trimestre anterior como filtro adicional;
  - duplica el reporte para una sede;
  - arma el stock valorizado por almacén;
  - arma las deudas vencidas con proveedores;
  - descarga los tres en Excel, CSV y PDF.

  Verificar que pasa.
- [x] 5.2 Documentar en `backend/README.md`:
  - el módulo en la tabla;
  - la sección de reportes: fuentes y sus permisos, el formato del diseño, operadores y fechas relativas, agrupación, fórmulas, gráfico, límites y exportación;
  - el cambio en el párrafo de pruebas.

  Actualizar la sección de simuladores con el nuevo paquete de exportación si hace falta. Verificar que los ejemplos coinciden con la API.
- [x] 5.3 Correr la suite completa (`mvn -o test` desde `backend`) y verificar que termina sin fallas, incluido `ArquitecturaModulosTest`.
