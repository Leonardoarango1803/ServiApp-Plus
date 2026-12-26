# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `CajaPorSedeTest` (en `pe/gestion/caja`) e `InventarioPorSedeTest` (en `pe/gestion/inventario`), con dos sedes y un usuario limitado a una. Cubrir cada operación de la tabla del design y cada escenario de las specs, y comprobar que no se guardó nada. Verificar que fallan antes de implementar.
- [x] 1.2 Cubrir en `InventarioPorSedeTest` editar, desactivar y mudar almacenes, y definir niveles.

## 2. Caja y fondo

- [x] 2.1 Revisar la sede en `CajasServicio.editar` y en `SesionesServicio` (consultar, abrir, movimientos, separar, cerrar) (D1).
- [x] 2.2 Revisar la sede en `FondoServicio.cerrarApartado`.
- [x] 2.3 Rechazar depósitos a cuentas de otra sede y adelantos o pagos a empleados de otra sede (D4).
- [x] 2.4 Aplicar la decisión D5 a `ConfiguracionCaja.establecer` y a los parámetros de caja en `ParametrosServicio.establecer`, sin sede.

## 3. Almacenes e inventario

- [x] 3.1 Revisar la sede en `AlmacenesServicio.actualizar` y `cambiarEstado`, y aplicar D5 a `definirNiveles`.
- [x] 3.2 Revisar la sede en ingresos, salidas, transferencias, ajustes y reversiones, y en la repetición por `Idempotency-Key` (D2, D3).
- [x] 3.3 En `TrasladosServicio`, revisar la sede antes que el estado al recibir y al despachar.

## 4. Documentación y verificación

- [x] 4.1 Documentar la regla en `backend/README.md`.
- [ ] 4.2 Contrastar la tabla del design con los 11 hallazgos del informe privado, que tiene el dueño. **Queda pendiente:** el dueño aceptó archivar sin esta comparación, anotada en el registro.
- [x] 4.3 Correr las pruebas de `caja`, `almacenes`, `inventario`, `ventas`, `compras`, `finanzas`, `planilla` y tienda web, `RutasApiTest` y `ArquitecturaModulosTest`.
- [x] 4.4 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1037 pruebas en 201 clases, 0 fallos y 1 omitida, repartidas en 3 copias del árbol.
- [x] 4.5 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: dos pasadas; la última, sin hallazgos.

## Workflow follow-up

- Archivar con sincronización de specs, hacer el commit y cerrar el issue #15, cuando el dueño lo pida.
