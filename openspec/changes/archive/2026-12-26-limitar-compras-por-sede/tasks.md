# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `ComprasPorSedeTest` (en `pe/gestion/compras`) con dos sedes y un usuario limitado a una. Cubrir cada fila de la tabla del design y cada escenario de las specs, y comprobar que no se guardó nada. Verificar que falla antes de implementar.

## 2. Documentos por id

- [x] 2.1 Revisar la sede en `ComprasServicio` (detalle, comprobante, anulación, clave repetida) (D1, D2).
- [x] 2.2 Revisar la sede en `AdjuntosServicio`, según el documento al que pertenece el adjunto.
- [x] 2.3 Revisar la sede en `PedidosServicio` (lecturas, líneas, cierre, anulación, trazabilidad).
- [x] 2.4 Revisar la sede en `RecepcionesServicio` (detalle, avance, gastos, aprobación, anulación).

## 3. Dinero y proveedores

- [x] 3.1 Revisar la sede en los abonos y su clave repetida (D1, D2).
- [x] 3.2 Limitar a las sedes de la persona el estado de cuenta, la deuda y el historial de costos (D3).
- [x] 3.3 Rechazar el pago desde una cuenta de otra sede y el gasto a un empleado de otra sede (D4).

## 4. Documentación y verificación

- [x] 4.1 Documentar la regla en `backend/README.md`.
- [ ] 4.2 Contrastar la tabla del design con los 11 hallazgos del informe privado, que tiene el dueño. **Queda pendiente:** el dueño aceptó archivar sin esta comparación, anotada en el registro.
- [x] 4.3 Correr las pruebas de `compras`, `caja`, `finanzas` e `inventario`, `RutasApiTest` y `ArquitecturaModulosTest`.
- [x] 4.4 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1048 pruebas en 202 clases, 0 fallos y 1 omitida, repartidas en 3 copias del árbol.
- [x] 4.5 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: dos pasadas; la última, sin defectos de este cambio.

## Workflow follow-up

- Archivar con sincronización de specs, hacer el commit y cerrar el issue #12, cuando el dueño lo pida.
