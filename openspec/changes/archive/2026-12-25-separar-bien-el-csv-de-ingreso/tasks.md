# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `IngresoCsvTest` en `app/src/test/java/pe/gestion/inventario`, con un caso por escenario de la spec. Comprobar el stock y el costo guardados, no solo la respuesta. Verificar que `ACE-01;7,5` falla antes de implementar.

## 2. Lectura del archivo

- [x] 2.1 Decidir el separador con la primera línea con texto (D1) y validar las columnas de cada línea (D3) en `MovimientosServicio.ingresarCsv`.
- [x] 2.2 Leer los números con la regla de D2, sin saltarse los topes de `NumerosAcotados`. Verificar con `IngresoCsvTest` y `NumerosEnormesTest` en verde.

## 3. Documentación y verificación

- [x] 3.1 Documentar el formato del archivo en `backend/README.md`, con el caso de D4, y quitar el pendiente de `PROTOTYPE/diseno/05-productos-y-almacen/DISENO.md`.
- [x] 3.2 Correr las pruebas del área: `IngresoCsvTest`, `InventarioTest`, `NumerosEnormesTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. 1007 pruebas, 0 fallos y 1 omitida, repartidas en tres copias del árbol y con los dos cambios del día juntos.
- [x] 3.4 Revisión de seguridad del diff, con aprobación previa del dueño. La hizo un revisor independiente sin la skill `security-audit`. Resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Archivar con sincronización de specs, hacer el commit y cerrar el issue #23, cuando el dueño lo pida.
