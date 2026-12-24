# Proposal

## Why

Cada módulo trae sus reportes fijos: el resumen de ventas, el kárdex, la rentabilidad o el reporte de promociones. Pero cada dueño quiere ver sus números a su manera: las ventas de una sede por categoría y por medio de pago, el stock valorizado de un almacén, las deudas con proveedores que vencen este mes o los gastos del trimestre. Hoy, para eso, exporta varias pantallas y las cruza a mano en una hoja de cálculo. Con todos los módulos de la tienda ya en marcha, falta una forma de armar esos reportes sin pedir uno nuevo al equipo de desarrollo cada vez.

## What Changes

- **Fuentes de datos para reportes.** Cada módulo publica sus datos en una vista de solo lectura, con campos de nombre, tipo y valores posibles. Estas son las fuentes:

  | Grupo | Fuentes |
  |---|---|
  | Ventas | líneas vendidas (con costo y margen), ventas, pagos de ventas |
  | Inventario | stock por almacén y ubicación, kárdex |
  | Compras | líneas compradas, cuentas por pagar a proveedores |
  | Caja | movimientos, cierres |
  | Gastos y cobranzas | obligaciones de gastos fijos, cuentas por cobrar, cobros |

  Una fuente solo está disponible con su módulo activo y con el permiso de ver de ese módulo.
- **Reportes personalizados.** La empresa diseña reportes sobre una fuente y los guarda con nombre. Todos sus usuarios con permiso pueden verlos. Cada reporte define:
  - las **columnas**: elegidas, ordenadas y renombradas;
  - los **filtros**: igual, contiene, en lista, entre, mayor, vacío y otros, más fechas relativas como hoy, últimos N días, mes actual o mes anterior;
  - el **orden**;
  - la **agrupación** en uno o dos niveles, con suma, conteo, promedio, mínimo y máximo, subtotales por grupo y total general;
  - las **columnas calculadas**, con fórmulas simples entre columnas numéricas (por ejemplo, margen % = margen / venta neta × 100). En un reporte agrupado, la fórmula se calcula sobre los totales del grupo;
  - un **gráfico** opcional: barras, líneas o torta. La API devuelve sus categorías y series listas para dibujar.

  Un reporte se ejecuta con filtros adicionales, como otro rango de fechas, sin cambiarlo. También se puede previsualizar un diseño sin guardarlo, y duplicar o eliminar un reporte.
- **Exportación** de cualquier reporte, con sus filtros y agrupaciones:
  - a Excel (`.xlsx`) y CSV, con la escritura sin librerías que ya existe;
  - a PDF, con título, filtros aplicados, fecha de generación, encabezado repetido en cada página, subtotales, totales y numeración de páginas.

## Capabilities

### New Capabilities
- `tienda/fuentes-reporte`: catálogo de fuentes de datos de solo lectura publicadas por los módulos, con sus campos, tipos, valores y reglas de acceso.
- `tienda/reportes-personalizados`: diseño, guardado y ejecución de reportes sobre una fuente: columnas, filtros, fechas relativas, orden, agrupación con subtotales, columnas calculadas y gráfico.
- `tienda/exportacion-reportes`: descarga de un reporte en Excel, CSV y PDF.

### Modified Capabilities

(ninguna)

## Impact

- **Módulo Maven nuevo `tienda/reportes`.** Depende solo de `compartido`. Las fuentes se registran con un contrato en `compartido.api` que implementa cada módulo.
- **Módulo de plataforma `REPORTES`.** Permisos `REPORTES:VER` (ver, ejecutar y exportar) y `REPORTES:DISENAR` (crear, editar y eliminar). Viene en los planes PRUEBA y PRO.
- **Módulos que publican fuentes.** Ventas, inventario, compras, caja y finanzas: cada uno agrega sus vistas `rpt_…` en una migración propia y la clase que describe sus campos.
- **Exportación compartida.** `Tabla`, `Csv` y `Xlsx` pasan de `tienda/simuladores` a `compartido`, junto con el nuevo `Pdf` escrito a mano, para que la usen simuladores y reportes.
- **Base de datos.**
  - Migración de control con el módulo y sus permisos.
  - Migraciones de empresa con la tabla `reporte` y las vistas de cada fuente.
- **API.** `/api/v1/reportes/…`: fuentes, CRUD, vista previa, ejecución, gráfico y exportación.
- **Dependencias.** Ninguna nueva: el PDF se escribe a mano con las fuentes estándar del formato.
- **Documentación y pruebas.**
  - Sección en `backend/README.md`.
  - Pruebas unitarias del intérprete de fórmulas, del armado de la consulta y de los archivos.
  - Pruebas de integración por fuente y una prueba de extremo a extremo.
