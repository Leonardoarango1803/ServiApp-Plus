# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Crear `CierreSimultaneoTest`, con la ayuda `aLaVez`: el cierre primero y después una venta, una anulación, una devolución y un cobro. Comprobar el 409, que la sesión cerrada no suma movimientos y que no cambian la venta, el stock ni la deuda.
- [x] 1.2 Agregar el cierre primero con un pago de compra, la anulación de una compra, un pago de planilla (en `CargosSimultaneosTest`) y un retiro de una cuenta a la caja. Comprobar lo mismo, y que el saldo de la cuenta no cambia.
- [x] 1.3 Agregar el caso inverso: la venta primero y después el cierre, que la cuenta en el esperado. Ya debería funcionar; queda para que no se rompa.
- [x] 1.4 Verificar que 1.1 y 1.2 fallan con el código actual. Si alguno no falla, revisar la prueba y avisar al dueño. Resultado: fallan las 7. La inversa ya funcionaba.

## 2. Corrección

- [x] 2.1 Recargar la sesión en `SesionesServicio.bloquearAbierta` y en `RegistroCajaServicio.registrar` (D1). Verificar con las pruebas anteriores en verde.
- [x] 2.2 Correr la clase nueva diez veces seguidas sin fallos.

## 3. Documentación y verificación

- [x] 3.1 Escribir en `backend/README.md` qué pasa con una operación que coincide con el cierre.
- [x] 3.2 Correr las pruebas de `caja`, `ventas`, `compras`, `planilla`, `finanzas` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1100 pruebas en 209 clases, 0 fallos y 1 omitida. La prueba de anular una compra se agregó después, en la revisión, y pasa.
- [x] 3.4 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: sin hallazgos abiertos de este cambio.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-26, sin cambios.
- Archivar con sincronización de specs y hacer el commit con `Closes #51`, cuando el dueño lo pida.
