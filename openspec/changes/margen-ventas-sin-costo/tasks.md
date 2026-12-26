# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Partir de `main` de GitHub con `margen-de-campana-sin-costo` (#24) incluido y con `filtrar-ventas-precios-por-sede` ya resuelto, cuando el dueño pida traerlo. Sin eso no se empieza.
- [ ] 1.2 Agregar a `CampanasTest` los cuatro escenarios de `tienda/campanas`. Verificar que los tres primeros fallan con el código actual.
- [ ] 1.3 Agregar a `RentabilidadCalculoTest` el producto sin costo y el orden, y a `RentabilidadTest` la descarga. Verificar que fallan.
- [ ] 1.4 Agregar a `EscenariosTest` la comparación de una promoción y de un precio con ventas sin costo, y a `SimuladoresCanalesTest` la de una campaña con dos canales. Verificar que fallan.
- [ ] 1.5 Agregar a `SimuladoresCanalesTest` los dos escenarios de `tienda/simuladores`. Verificar que el primero da 207.50 en el canal con el código actual.

## 2. Corrección

- [ ] 2.1 `ResultadosCampanaServicio`: margen solo con costo, unidades y venta sin costo, y `productosSinCosto` (D1 a D3). Verificar con 1.2 en verde.
- [ ] 2.2 `HistorialVentas`: entregar vacío el costo que falta (D1).
- [ ] 2.3 `Rentabilidad` y `RentabilidadServicio`: margen, porcentajes, orden, campos nuevos y columna del archivo (D2 a D4). Verificar con 1.3 en verde.
- [ ] 2.4 `EscenariosServicio`: margen real vacío, `realSinCosto` y columna del archivo (D5). Verificar con 1.4 en verde.
- [ ] 2.5 `SimuladorPromocion` y `SimulacionServicio`: ajuste del cupo por producto en cada canal, sin `escalarTotal` (D6). Verificar con 1.5 en verde.

## 3. Documentación y verificación

- [ ] 3.1 Actualizar `backend/README.md`: resultados de campañas, rentabilidad, comparación, escenarios de promoción ya guardados y la diferencia con `VENTAS_LINEAS`. Revisar los `DISENO.md` que mencionen estos márgenes.
- [ ] 3.2 Correr los paquetes `precios`, `simuladores` y `reportes`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #32` y `Closes #33`, cuando el dueño lo pida.
