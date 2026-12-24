# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `app/src/test/java/pe/gestion/reportes/ReportesPorSedeTest.java`, que extiende `PruebaReportes`, con la preparación común. Verificar con `mvn -o -pl app -Dtest=ReportesPorSedeTest verify`: compila y la preparación corre. La preparación arma:
  - una empresa PRO con las sedes "CENTRO" (principal) y "NORTE";
  - un rol sin `CONFIGURACION:TODAS_LAS_SEDES` y un usuario asignado solo a "NORTE", por el mismo camino que `AlmacenesPorSedeTest.usuarioDeSede`;
  - ventas detalladas en "CENTRO" y en "NORTE";
  - un almacén en cada sede con ingresos del mismo producto;
  - un movimiento de caja en cada sede;
  - los gastos fijos "Luz Centro" (sede "CENTRO") y "Contador" (sin sede).
- [x] 1.2 Escribir una prueba por escenario de los specs. Al principio deben fallar, salvo las que ya cumple el código. Escenarios:
  - `VENTAS_LINEAS` agrupado por sede: el usuario de "NORTE" solo ve su grupo y su total; el administrador ve ambos;
  - vista previa de `KARDEX`: solo las filas del almacén de "NORTE";
  - descarga CSV de `STOCK` con total: solo las filas de "NORTE" y su total;
  - `CAJA_MOVIMIENTOS`: solo las cajas de "NORTE";
  - reporte guardado por el administrador con sede `IGUAL` "CENTRO": 200 y cero filas para el usuario de "NORTE";
  - filtro adicional sede `DISTINTO` "NORTE": 200 y cero filas;
  - `GASTOS`: el usuario de "NORTE" ve "Contador" y no "Luz Centro" (supuesto de la opción A, ver `design.md`);
  - inventario de fuentes: todas las fuentes registradas declaran columna de sede, sin excepciones hoy;
  - catálogo sin campo de sede, y un reporte con la columna `sedeId` da error de validación.
- [x] 1.3 En `CatalogoFuentesTest`:
  - agregar `columnaSede` al record de prueba `Fuente`;
  - agregar el caso de una columna de sede no válida (`sede_id; drop table venta`), que `verificar` rechaza.

  En `MotorReportesTest`, agregar los casos de `ConstructorConsulta.armar`:
  - con sedes, la primera condición es `(sede_id IS NULL OR sede_id = ANY(?))` en datos, conteo, totales y `ROLLUP`, con el parámetro `Lista("uuid", …)` primero;
  - sin sedes (`null`), o con una fuente sin columna de sede, el SQL es idéntico al de hoy.

  Verificar que compilan y fallan por lo que falta implementar.

## 2. Vistas con `sede_id`

- [x] 2.1 Confirmar la siguiente versión libre de `db/empresa` (hoy V1_59) y que ningún cambio en curso la tome. Crear una migración por módulo. Cada una copia la definición vigente de cada vista, según la tabla de `design.md`, y agrega `sede_id` como última columna con `CREATE OR REPLACE VIEW`:
  - ventas: `rpt_ventas_lineas`, `rpt_ventas`, `rpt_ventas_devoluciones` (de V1_56), `rpt_ventas_pagos`, `rpt_cuentas_cobrar` y `rpt_cobros` (de V1_27);
  - inventario: `rpt_stock` y `rpt_kardex`;
  - compras: `rpt_compras_lineas` y `rpt_cuentas_pagar`;
  - caja: `rpt_caja_movimientos` y `rpt_cierres_caja`;
  - finanzas: `rpt_gastos`.

  Verificar con `FuentesVentasTest`, `FuentesOperacionTest` y `EjecucionReportesTest`: los montos no cambian y las migraciones corren.

## 3. Motor de reportes

- [x] 3.1 Agregar `String columnaSede()`, sin valor por defecto, a `FuenteReporte`, y el componente `columnaSede` al record `Simple`, después de `campoFecha`. Pasar `"sede_id"` en las 13 declaraciones de `FuentesReporteVentas`, `FuentesReporteInventario`, `FuentesReporteCompras`, `FuentesReporteCaja` y `FuentesReporteFinanzas`. Validar la columna en `CatalogoFuentes.verificar`. Verificar con `CatalogoFuentesTest` y compilando con `mvn -o -q -DskipTests install`.
- [x] 3.2 Agregar el argumento `Set<UUID> sedes` a `ConstructorConsulta.armar` y la condición `(<columnaSede> IS NULL OR <columnaSede> = ANY(?))` como primera condición del `WHERE` (D3). Verificar con los casos nuevos de `MotorReportesTest`.
- [x] 3.3 Inyectar `SedeConsulta` en `EjecucionReportes` y pasar `sedes.accesibles().orElse(null)` a `armar` en `correr` (D4). Verificar con todas las pruebas de `ReportesPorSedeTest`, y que `ReportesTest`, `ExportacionReportesTest` y `EjecucionReportesTest` sigan pasando.

## 4. Comprobaciones de sede fuera de los reportes (issue #9)

- [x] 4.1 Pruebas primero, en una clase nueva `app/src/test/java/pe/gestion/ventas/VentasPorSedeTest.java`, con la empresa de dos sedes y el usuario limitado a "NORTE" como en 1.1. Al principio deben fallar. Casos:
  - anular una venta de "CENTRO" → 403 `SEDE_NO_PERMITIDA`, con la venta, el stock y la caja sin cambios;
  - anular una venta de "NORTE" → 200, como hoy;
  - `GET /api/v1/ventas/{id}` de una venta de "CENTRO" → 404;
  - el detalle de un reporte diario de "CENTRO" → 404, en una empresa en modo de reporte diario;
  - el uso de promociones sin `sedeId` → solo los usos de "NORTE"; con `sedeId` de "CENTRO" → 403, como hoy;
  - con acceso total, las cuatro operaciones como hoy.
- [x] 4.2 `VentasServicio.anular`: `sedes.resolverParaEscribir(v.getSedeId())` justo después de `bloquear` (D7).
- [x] 4.3 `VentasServicio.consultar` y `ReportesDiariosServicio.consultar`: 404 si `!sedes.tieneAcceso(sedeId)` (D8).
- [x] 4.4 `ReportePromocionesServicio.reporte` y las dos consultas `resumen` de `RepositoriosPrecios`: el conjunto de sedes accesibles cuando no llega `sedeId` (D9). Verificar 4.2 a 4.4 con `VentasPorSedeTest` en verde, y con `VentasTest`, `DevolucionesTest`, `CajaOperacionTest` y `CajaExtremoAExtremoTest` (reporte diario), y `PromocionesTest` y `VentasPromocionesTest`.

## 5. Documentación y verificación

- [x] 5.1 Actualizar `backend/README.md`, sección "Reportes personalizados (módulo `REPORTES`)", párrafo de fuentes. Debe explicar:
  - la ejecución, la vista previa y la descarga traen solo las filas de las sedes del usuario;
  - `KARDEX` toma la sede del almacén;
  - los gastos de toda la empresa se ven (supuesto A);
  - un filtro por una sede ajena da un reporte vacío y no 403;
  - las devoluciones entre sedes en `VENTAS_LINEAS` y `VENTAS_DEVOLUCIONES`;
  - cada fuente nueva declara su columna de sede.

  Agregar `completar-filtros-por-sede` a la lista de cambios cubiertos por las pruebas. En las secciones de ventas, reportes diarios y promociones, anotar el 403 de la anulación, los 404 del detalle y el uso de promociones por sede. Verificar leyendo las secciones.
- [x] 5.2 Correr las pruebas del área, sin otro Maven en el árbol: `ReportesPorSedeTest`, `VentasPorSedeTest`, `VentasTest`, `DevolucionesTest`, `CajaOperacionTest`, `PromocionesTest`, `VentasPromocionesTest`, `ReportesTest`, `CatalogoFuentesTest`, `MotorReportesTest`, `EjecucionReportesTest`, `ExportacionReportesTest`, `ExportacionTest`, `FuentesVentasTest`, `FuentesOperacionTest`, `ReportesModuloTest`, `ReportesExtremoAExtremoTest`, `SedeEnConsultasTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 5.3 Correr la suite completa con `mvn -o verify` en segundo plano. Debe terminar con 0 fallos.
  - El dueño pidió hacer el commit antes y correr la suite completa después (2026-12-24). La suite completa pasó después del commit `1ec3174`: 936 pruebas, 0 fallos, 3 omitidas (2 h 36 min).
- [x] 5.4 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`, y corregir o abrir un issue por cada hallazgo.
  - Resultado (2026-12-24): sin hallazgos; anotado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Archivar el cambio con sincronización de specs, con aprobación del dueño.
- Commit `security(sedes): filtrar por sede los reportes personalizados, la anulación y los detalles de ventas` con `Refs: openspec/changes/archive/<fecha>-completar-filtros-por-sede`, `Closes #6` y `Closes #9`, y luego push.
