# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `FinanzasPorSedeTest` (en `pe/gestion/finanzas`) con dos sedes y un usuario limitado a una. Cubrir cada fila de la tabla del design y cada escenario de las specs, y comprobar que no se guardó nada ni se movió dinero. Verificar que falla antes de implementar.

## 2. Registros por id

- [x] 2.1 Revisar la sede en `CuentasServicio`: detalle, movimientos, edición, estado, ajuste, anulación y liquidaciones (D1).
- [x] 2.2 Revisar la sede en `PrestamosServicio`: detalle, pagos, anulaciones, cambios y clave repetida (D1, D2).
- [x] 2.3 Revisar la sede en `GastosFijosServicio`: gasto, obligaciones, pagos y clave repetida (D1, D2).
- [x] 2.4 Revisar la sede en `AlquileresServicio`: contrato, cuotas, cargos, pagos y clave repetida (D1, D2).

## 3. Dinero, sumas y datos cruzados

- [x] 3.1 Rechazar la cuenta de otra sede en `DineroFinanzas`, traslados, retiros, tarjetas y medios de pago (D3).
- [x] 3.2 Filtrar préstamos, vencimientos, intereses, liquidaciones, medios de pago y neto (D6).
- [x] 3.3 Limitar los datos cruzados entre préstamos y compras, y entre alquileres y gastos (D4).
- [x] 3.4 Exigir acceso a todas las sedes para lo que es de toda la empresa (D5).

## 4. Documentación y verificación

- [x] 4.1 Documentar la regla en `backend/README.md`.
- [ ] 4.2 Contrastar la tabla del design con los 11 hallazgos del informe privado, que tiene el dueño. **Queda pendiente:** el dueño aceptó archivar sin esta comparación, anotada en el registro.
- [x] 4.3 Correr las pruebas de `finanzas`, `compras`, `caja` y `notificaciones`, `RutasApiTest` y `ArquitecturaModulosTest`.
- [x] 4.4 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1059 pruebas en 203 clases, 0 fallos y 1 omitida, repartidas en 3 copias del árbol.
- [x] 4.5 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: dos pasadas; la última, sin defectos de este cambio.

## Workflow follow-up

- Archivar con sincronización de specs, hacer el commit y cerrar el issue #13, cuando el dueño lo pida.
