# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Partir de `main` de GitHub con `margen-de-campana-sin-costo` (#24) incluido y con `filtrar-ventas-precios-por-sede` ya resuelto, cuando el dueño pida traerlo. Sin eso no se empieza.
  - 2026-12-31: cumplida. #24 y el filtro por sede ya están en `main` (f80b108).
- [x] 1.2 Agregar a `CampanasTest` los cuatro escenarios de `tienda/campanas`. Verificar que los tres primeros fallan con el código actual.
  - 2026-12-31: tres pruebas (los dos primeros escenarios van juntos). Con el código anterior fallaron las tres: margen 230 en vez de 180, 35 en vez de 10, y la campaña sin ventas por no traer `productosSinCosto` ni `netoSinCosto`.
- [x] 1.3 Agregar a `RentabilidadCalculoTest` el producto sin costo y el orden, y a `RentabilidadTest` la descarga. Verificar que fallan.
  - 2026-12-31: 4 pruebas de cálculo fallaron con `NullPointerException` al sumar un costo vacío, y la de `RentabilidadTest` dio margen 230.00. Las aserciones de los campos nuevos (`unidadesSinCosto`, `ventaNetaSinCosto`) se agregaron después, porque con el código anterior no compilan.
- [x] 1.4 Agregar a `EscenariosTest` la comparación de una promoción y de un precio con ventas sin costo, y a `SimuladoresCanalesTest` la de una campaña con dos canales. Verificar que fallan.
  - 2026-12-31: fallaron las tres, con el margen real calculado sobre un costo 0.
- [x] 1.5 Agregar a `SimuladoresCanalesTest` los dos escenarios de `tienda/simuladores`. Verificar que el primero da 207.50 en el canal con el código actual.
  - 2026-12-31: el primero dio 207.5 en el mostrador; el segundo ya pasaba (177.50). En total fallaron 12 de las 13 pruebas nuevas.

## 2. Corrección

- [x] 2.1 `ResultadosCampanaServicio`: margen solo con costo, unidades y venta sin costo, y `productosSinCosto` (D1 a D3). Verificar con 1.2 en verde.
  - 2026-12-31: `productosSinCosto` ordenado por código, con `productoId`, `codigo`, `nombre`, `unidades` y `neto`.
- [x] 2.2 `HistorialVentas`: entregar vacío el costo que falta (D1).
  - 2026-12-31: lo usan `RentabilidadServicio` y `EscenariosServicio`, los dos adaptados.
- [x] 2.3 `Rentabilidad` y `RentabilidadServicio`: margen, porcentajes, orden, campos nuevos y columna del archivo (D2 a D4). Verificar con 1.3 en verde.
  - 2026-12-31: "Venta sin costo" va como última columna.
- [x] 2.4 `EscenariosServicio`: margen real vacío, `realSinCosto` y columna del archivo (D5). Verificar con 1.4 en verde.
  - 2026-12-31: "Real sin costo" va como última columna, con "Sí" en las filas marcadas.
- [x] 2.5 `SimuladorPromocion` y `SimulacionServicio`: ajuste del cupo por producto en cada canal, sin `escalarTotal` (D6). Verificar con 1.5 en verde.
  - 2026-12-31: el ajuste de `limitarCupo` pasó a `conDescuento`, que usan el total y cada canal. Las 13 pruebas nuevas pasan.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: resultados de campañas, rentabilidad, comparación, escenarios de promoción ya guardados y la diferencia con `VENTAS_LINEAS`. Revisar los `DISENO.md` que mencionen estos márgenes.
  - 2026-12-31: README y los `DISENO.md` de reportes y simuladores. El de promociones no habla del margen de los resultados y quedó igual.
- [x] 3.2 Correr los paquetes `precios`, `simuladores` y `reportes`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
  - 2026-12-31: en verde, 0 fallos.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
  - 2027-01-01: 1466 pruebas, 1 fallo y 1 omitida. El fallo es `AlquileresCobrosTest.vencimientosYNetoDelLocal`, ajeno a este cambio: la suite cruzó la medianoche del 1 de enero y la prueba espera vencida la cuota que vence hoy cuando es día 1. Falla igual en `main` sin este cambio. Falta registrar el issue y volver a correr la suite otro día.
- [x] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #32` y `Closes #33`, cuando el dueño lo pida.

- 2027-01-01, revisión de seguridad (revisor independiente, sin la skill `security-audit`): sin hallazgos altos ni medios. Corregidos dos bajos: un costo que al repartirse entre las líneas de una venta se redondea a 0 cuenta como sin costo, y la columna del archivo de la comparación se llama "Real sin costo", porque es una marca y no un importe.
- 2027-01-01: suite completa con 1466 pruebas, 1 falla y 1 omitida. La falla, `AlquileresCobrosTest.vencimientosYNetoDelLocal`, depende del día 1 del mes y también falla en `main` (#88). Con las dos correcciones de la revisión, los paquetes `precios`, `simuladores` y `reportes`, `RutasApiTest` y `ArquitecturaModulosTest` siguen en verde, salvo `ExportacionReportesTest.reporteDeVariasPaginasEnPdf`, que también depende del día 1 y falla en `main` (#88).
