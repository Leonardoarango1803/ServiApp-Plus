# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `LimpiezaCostosTest` en `app/src/test/java/pe/gestion/reportes`, sin base de datos: columnas, fórmulas que usan un costo, filtros, orden, series del gráfico, diseño sin columnas y agrupación por un costo. Verificar que fallan antes de implementar.
- [x] 1.2 Crear `ReportesCostosTest` en el mismo paquete, con un caso por escenario nuevo de fuentes, reportes y descargas. Revisar que el JSON y los tres formatos no contengan el costo ni el margen. Verificar que fallan.
- [x] 1.3 Agregar los escenarios nuevos a `ComparativoSedesTest` y `RentabilidadTest`. Verificar que fallan.

## 2. Permiso y fuentes

- [x] 2.1 Migración de control con `INVENTARIO:COSTOS` (D1, D2). Verificar que el rol de administración de una empresa nueva y de una existente lo tiene, y que otro rol no.
- [x] 2.2 Marca de costo en `Campo` y en los siete campos (D3), con la prueba que revisa todas las fuentes.

## 3. Reportes

- [x] 3.1 Limpieza del diseño (D4). Verificar con `LimpiezaCostosTest` en verde.
- [x] 3.2 Catálogo, lista, detalle, ejecución, vista previa y descarga según D4 a D6. Verificar con `ReportesCostosTest` en verde.

## 4. Comparativo y ganancia

- [x] 4.1 Indicadores ocultos en `ComparativoSedes` (D7).
- [x] 4.2 Rentabilidad con cualquiera de los dos permisos (D8). Verificar con las pruebas de 1.3 en verde.

## 5. Documentación y verificación

- [x] 5.1 Actualizar `backend/README.md`: permiso, comparativo, rentabilidad y reportes. En `PROTOTYPE/diseno/10-reportes` y `12-ajustes`, usar el nombre del permiso, quitarlo de lo que falta en el backend y ocultar a la encargada el valor de los traslados.
- [x] 5.2 Correr las pruebas del área: las de 1.1 a 1.3, todo el paquete `reportes`, `SimuladoresModuloTest`, `SimuladoresExtremoAExtremoTest`, `MultiSedeExtremoAExtremoTest`, `SedeEnConsultasTest`, `DevolucionesTest`, `PlanesModulosTest`, `PermisosReservadosTest`, `NumerosEnormesTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Adaptar las que esperan costos con un rol limitado. Todas en verde.
- [x] 5.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [x] 5.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Programado el 2026-12-31.
- Archivar con sincronización de specs y hacer el commit con `Closes #30`, cuando el dueño lo pida.
