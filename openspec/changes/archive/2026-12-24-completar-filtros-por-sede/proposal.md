# Proposal

## Why

Un usuario limitado a algunas sedes, con REPORTES:VER y el permiso de ver de un módulo, arma hoy un reporte personalizado con datos de **todas** las sedes: las vistas `rpt_*` no filtran por sede y el motor de reportes no aplica `SedeConsulta`. La regla de `plataforma/acceso-sedes` dice que las consultas de datos con sede devuelven solo las sedes del usuario, y el resto de lecturas ya la cumple. Es el issue #6 (severidad baja: los datos son de la misma empresa).

La revisión de seguridad del issue #7 encontró además cuatro lugares fuera de los reportes personalizados con la misma falta, ahora en el issue #9:
- `VentasServicio.anular` no comprueba la sede de la venta. Un usuario de otra sede con `VENTAS:ANULAR` la anula, y eso revierte stock, cobros, finanzas, promociones y comprobante. Es de severidad **media**.
- Tres lecturas no aplican la regla de sedes:
  - `GET /api/v1/ventas/{id}`;
  - el detalle de un reporte diario por id;
  - el reporte de uso de promociones sin `sedeId`.

Se resuelven juntos porque es la misma regla y el mismo tipo de prueba.

## What Changes

- **Filas de las sedes del usuario.** La ejecución, la vista previa y la descarga de un reporte traen solo las filas de las sedes del usuario. Los subtotales, totales, conteo de filas y gráfico se calculan sobre esas filas.
- **Las 13 fuentes tienen sede.** 12 la toman de su campo `sede`; `KARDEX`, que no tiene ese campo, la toma del almacén de cada fila.
- **Filtro por una sede ajena.**
  - Un filtro sobre el campo `sede` se suma al límite de sedes y nunca lo amplía.
  - Si nombra una sede ajena, el reporte sale vacío, sin 403: los reportes no reciben `sedeId` y el campo `sede` es un texto.
- **Registros de toda la empresa.** Los gastos fijos sin sede siguen visibles para quien pueda usar la fuente `GASTOS`, como en `GET /api/v1/gastos-fijos`. El dueño eligió esta opción (A) el 2026-12-23; ver `design.md`, "Decisión del dueño".
- **Cada fuente declara su sede.** Toda fuente publicada indica la columna de sede de su vista o se declara de toda la empresa. Así, una fuente nueva no queda sin filtrar por olvido.
- Un usuario con acceso a todas las sedes, un acceso de soporte y los procesos sin usuario de empresa siguen viendo todo, sin cambios.
- **Anulación de una venta de otra sede (#9).** `POST /api/v1/ventas/{id}/anulacion` exige acceso a la sede de la venta, como la devolución. Sin acceso responde 403 `SEDE_NO_PERMITIDA` y no cambia nada.
- **Detalle por id de una venta o de un reporte diario de otra sede (#9).** Responde 404, igual que si no existiera, como el kárdex de un almacén ajeno.
- **Uso de promociones sin `sedeId` (#9).** Suma solo las sedes del usuario. Con `sedeId` ya comprueba el acceso.
- **Contrato de la API.** No es **BREAKING**: las rutas, los cuerpos y las respuestas mantienen su forma. El catálogo de fuentes no cambia y la columna de sede nueva no se expone como campo.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/fuentes-reporte`: nuevos requisitos "Fuentes limitadas a las sedes del usuario", "Filtro por una sede ajena", "Registros de toda la empresa en las fuentes" y "Sede declarada en cada fuente".
- `plataforma/acceso-sedes`: nuevos requisitos:
  - "Reportes personalizados por sede";
  - "Anulación de una venta de otra sede";
  - "Detalle por id de registros de otra sede";
  - "Reporte de uso de promociones por sede".

## Impact

- **Código:**
  - `compartido`: `FuenteReporte` agrega la columna de sede (`columnaSede`), también en el record `Simple`.
  - `tienda/reportes`:
    - `CatalogoFuentes.verificar` valida la columna de sede;
    - `ConstructorConsulta.armar` agrega la condición de sedes;
    - `EjecucionReportes` resuelve las sedes con `SedeConsulta.accesibles()`.
  - `tienda/ventas`, `tienda/inventario`, `tienda/compras`, `tienda/caja` y `tienda/finanzas`: sus `FuentesReporte*` declaran `sede_id`, y sus vistas `rpt_*` exponen esa columna.
  - `tienda/ventas`: `VentasServicio.anular` llama a `sedes.resolverParaEscribir` sobre la sede de la venta. `VentasServicio.consultar` y `ReportesDiariosServicio.consultar` responden 404 si el usuario no tiene acceso a la sede del registro.
  - `tienda/precios`: `ReportePromocionesServicio.reporte` limita a `SedeConsulta.accesibles()` cuando no llega `sedeId`. Sus dos consultas `resumen` de `RepositoriosPrecios` aceptan un conjunto de sedes.
- **Base de datos:** una migración por módulo dueño de vistas, con `CREATE OR REPLACE VIEW` y la columna `sede_id` al final. No cambian tablas ni datos.
- **API:** sin cambios de forma. La documentación del backend explica el filtro.
- **Dependencias:** ninguna nueva. `reportes` ya depende de `compartido`, donde está `SedeConsulta`.
- **Pruebas:**
  - una clase de integración nueva con un usuario limitado a una sede en una empresa con dos sedes;
  - el ajuste de `CatalogoFuentesTest` y de `MotorReportesTest`.
- **Fuera de alcance:**
  - agregar un parámetro `sedeId` a la ejecución o a la descarga;
  - exponer `sede` como campo nuevo en `KARDEX`;
  - indicar en el PDF que el reporte está limitado a las sedes del usuario.
