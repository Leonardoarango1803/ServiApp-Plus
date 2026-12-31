# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Partir de `main` de GitHub con `limitar-personal-por-sede` (#14) incluido, cuando el dueño pida traerlo. Sin eso no se empieza.
- [x] 1.2 Crear `PlanillaSimultaneaTest` con las dos anulaciones a la vez, en la caja y en el fondo. Forzar el cruce reteniendo el periodo desde otra transacción hasta que las dos esperan. Verificar que con el código actual se registran dos reversiones.
- [x] 1.3 Agregar a la misma clase planilla y propuesta de asistencia a la vez, con dos homónimos, dos pagos de los mismos empleados en orden contrario y el mismo envío dos veces. Verificar que los cruces fallan con el código actual. Resultado: fallan los dos pagos y el envío repetido; planilla y asistencia a la vez pasa también con el código anterior.
- [x] 1.4 Agregar a `PagosCajaFondoTest` las claves parecidas, la misma clave con otro periodo y con otro origen, el lote con un neto 0.00, la repetición de un pago anulado y la clave de 101 caracteres.

## 2. Corrección

- [x] 2.1 `anular`: leer el pago después de bloquear el periodo (D1). Verificar con 1.2 en verde.
- [x] 2.2 `pagar`: clave exacta, contenido distinto, largo y envíos a la vez (D2 a D4). Verificar con 1.4 en verde.
- [x] 2.3 Orden de los bloqueos en `pagar` (D5). `generarLote` y `proponer` no se cambian: se comprobó que no chocan. Verificar con 1.3 en verde.
- [x] 2.4 Correr `PlanillaSimultaneaTest` diez veces seguidas sin fallos.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: qué se toma por repetición, el largo de la clave y la anulación única.
- [x] 3.2 Correr las pruebas del área: todo el paquete `planilla`, incluida `PersonalPorSedeTest`, `PersonalTest`, `CajaOperacionTest`, `FondoGuardadoTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1155 pruebas, 0 fallos y 1 omitida. Una prueba que mide tiempo (`NumerosAcotadosTest`) falló por 3 ms con el equipo cargado; se repitió completa su parte, 388 pruebas, sin fallos.
- [x] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Marcar los tres hallazgos como corregidos en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: sin hallazgos altos; 1 medio y 3 bajos corregidos.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Revisión, cierre y subida autorizados el 2026-12-29.
- Archivar con sincronización de specs y hacer el commit con `Closes #35`, `Closes #36` y `Closes #37`, cuando el dueño lo pida.
