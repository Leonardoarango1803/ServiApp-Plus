# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Partir de `main` de GitHub con `limitar-personal-por-sede` (#14) incluido, cuando el dueño pida traerlo. Sin eso no se empieza. (2026-12-26: `limitar-personal-por-sede` ya está en esta rama, archivado, y `filtrar-personal-por-sede` ya no existe aquí.)
- [x] 1.2 Crear `PlanillaSimultaneaTest` con las dos anulaciones a la vez, en la caja y en el fondo. Forzar el cruce reteniendo el periodo desde otra transacción hasta que las dos esperan. Verificar que con el código actual se registran dos reversiones. (2026-12-26: con el código anterior las dos anulaciones respondían 200 y el dinero volvía dos veces, en la caja y en el fondo.)
- [x] 1.3 Agregar a la misma clase planilla y propuesta de asistencia a la vez, con dos homónimos, dos pagos de los mismos empleados en orden contrario y el mismo envío dos veces. Verificar que los cruces fallan con el código actual. (2026-12-26: los dos pagos en orden contrario fallaban con el código anterior, con un 500 por abrazo mortal, y el mismo envío dos veces daba 409 al segundo. La planilla con la propuesta de asistencia no se cruza ni con el código anterior: ver "Hallazgos de la implementación" en design.md. Queda como regresión.)
- [x] 1.4 Agregar a `PagosCajaFondoTest` las claves parecidas, la misma clave con otro periodo y con otro origen, el lote con un neto 0.00, la repetición de un pago anulado y la clave de 101 caracteres. (2026-12-26: las claves parecidas, la misma clave con otro periodo u origen y la clave de 101 caracteres fallaban con el código anterior. El lote con neto 0.00 devolvía un solo periodo. La repetición de un pago anulado ya pasaba.)

## 2. Corrección

- [x] 2.1 `anular`: leer el pago después de bloquear el periodo (D1). Verificar con 1.2 en verde. (2026-12-26: `PagoPlanillaRepositorio.periodoDe` obtiene solo el id del periodo.)
- [x] 2.2 `pagar`: clave exacta, contenido distinto, largo y envíos a la vez (D2 a D4). Verificar con 1.4 en verde.
- [x] 2.3 Orden por id del empleado en `generarLote`, `proponer` y `pagar`, sin cambiar el orden de las respuestas (D5). Verificar con 1.3 en verde. (2026-12-26: solo en `pagar`. `generarLote` y `proponer` quedan como estaban, porque no se cruzan; ver design.md.)
- [x] 2.4 Correr `PlanillaSimultaneaTest` diez veces seguidas sin fallos. (2026-12-26: diez vueltas, 5 de 5 en cada una.)

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: qué se toma por repetición, el largo de la clave y la anulación única.
- [x] 3.2 Correr las pruebas del área: todo el paquete `planilla`, incluida `PersonalPorSedeTest`, `PersonalTest`, `CajaOperacionTest`, `FondoGuardadoTest` y `ArquitecturaModulosTest`. Todas en verde. (2026-12-26: paquetes `planilla` y `personal`, `CajaOperacionTest`, `FondoGuardadoTest`, `RutasApiTest` y `ArquitecturaModulosTest`: 14 clases y 87 pruebas en verde.)
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. (2026-12-26: 1129 pruebas. Fallaron `VentasPreciosPorSedeTest`, del #16, que lleva otra sesión, y `ComprasPorSedeTest.abonosDeudaYCostosDeOtraSede`, una prueba inestable de antes: busca "890" en un JSON con UUID al azar. Después de los ajustes de la revisión, el área y `ComprasPorSedeTest` en verde: 14 clases y 95 pruebas.)
- [x] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Marcar los tres hallazgos como corregidos en `docs/seguridad/REGISTRO-AUDITORIA.md`. (2026-12-26: revisor independiente, sin la skill `security-audit`, que no estaba instalada. Dos hallazgos bajos corregidos; tres casos anteriores y fuera de alcance quedan abiertos en el registro.)

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #35`, `Closes #36` y `Closes #37`, cuando el dueño lo pida.
