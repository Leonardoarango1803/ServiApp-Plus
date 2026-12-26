# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `PersonalPorSedeTest` en `app/src/test/java/pe/gestion/planilla`, con una empresa de dos sedes y un usuario limitado a una. Cubrir cada operación de la tabla del design y cada escenario de las specs, y comprobar que no se guardó nada. Verificar que falla antes de implementar.

## 2. Personal y asistencia

- [x] 2.1 Revisar la sede en `PersonalServicio`, `CondicionesPagoServicio` y `CargosServicio` (D1, D2).
- [x] 2.2 Quitar el nombre y el identificador de los conflictos con empleados de otra sede (D4).
- [x] 2.3 Revisar la sede en `HorariosServicio` y `AsistenciaServicio`.
- [x] 2.4 Exigir acceso a todas las sedes para cambiar puestos y turnos (D5).

## 3. Planilla

- [x] 3.1 Revisar la sede en `PlanillaServicio`, con la del periodo o la del empleado (D3).
- [x] 3.2 Revisar la sede en `PagosPlanillaServicio`: pago, repetición, anulación, boleta e historial.

- [x] 3.3 Corregir lo que encontró la revisión de seguridad: lectura con bloqueo, borrador de un empleado que se mudó y edición sin `sedeId`, con sus pruebas.

## 4. Documentación y verificación

- [x] 4.1 Documentar la regla en `backend/README.md`.
- [ ] 4.2 Contrastar la tabla del design con los 6 hallazgos del informe privado, que tiene el dueño. **Queda pendiente:** el dueño aceptó archivar sin esta comparación, anotada en el registro.
- [x] 4.3 Correr las pruebas de `personal`, `plataforma` y `caja`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 4.4 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1023 pruebas en 199 clases, 0 fallos y 1 omitida, repartidas en 3 copias del árbol.
- [x] 4.5 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: tres pasadas; la última, sin hallazgos.

## Workflow follow-up

- Archivar con sincronización de specs, hacer el commit y cerrar el issue #14, cuando el dueño lo pida.
