# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Crear `FinanzasSimultaneasTest`, con la ayuda `aLaVez`: dos cobros en la misma cuenta, un cobro y una venta en la misma cuenta, dos confirmaciones del mismo abono, dos anulaciones del mismo movimiento manual y dos anulaciones del mismo pago de préstamo.
- [ ] 1.2 Agregar: una venta con tarjeta que entra mientras se confirma el abono de ese día, y un préstamo que se consulta mientras se paga.
- [ ] 1.3 Agregar una venta con dos medios asociados a la misma cuenta. Ya debería funcionar; queda para que no se rompa.
- [ ] 1.4 Verificar que 1.1 y 1.2 fallan con el código actual. Si alguno no falla, revisar la prueba y avisar al dueño.

## 2. Corrección

- [ ] 2.1 Recargar en los métodos que bloquean cuentas, préstamos, gastos fijos, obligaciones y contratos (D1).
- [ ] 2.2 Recargar la liquidación, el movimiento y el pago de préstamo (D2). Verificar con las pruebas anteriores en verde.
- [ ] 2.3 Correr la clase nueva diez veces seguidas sin fallos.

## 3. Documentación y verificación

- [ ] 3.1 Escribir en `backend/README.md` el comportamiento y la consulta para encontrar cuentas descuadradas (D3). Probar la consulta con una cuenta cuadrada y otra descuadrada.
- [ ] 3.2 Correr las pruebas de `finanzas`, `ventas`, `compras`, `caja` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 3.4 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-26, sin cambios.
- Archivar con sincronización de specs y hacer el commit con `Closes #45`, cuando el dueño lo pida.
