# Proposal

## Why

Cuando dos operaciones de finanzas coinciden, el dinero puede quedar mal contado (issue #45). El sistema lee un registro, espera su turno y sigue trabajando con lo que leyó antes de esperar.

Se probó con dos peticiones simultáneas y falla en estos casos:

| Coinciden | Debía quedar | Quedó |
|---|---|---|
| Dos cobros por Yape, de 40.00 y 30.00, en una cuenta con 1000.00 | 1070.00 | 1030.00 |
| Dos confirmaciones del mismo abono de tarjeta de 96.00 | 96.00 | 192.00 |
| Dos anulaciones del mismo egreso manual de 100.00 | 1000.00 | 1100.00 |
| Dos anulaciones del mismo pago de préstamo de 2000.00 | Se deben 5000.00 | Se deben 7000.00 |
| Ver un préstamo de interés mensual mientras se paga | Se ven 3000.00 | Se ven 5000.00, aunque el pago se guarda bien |

El primer caso no estaba en el issue y es el más importante: nadie repite nada, basta con que dos clientes paguen a la vez. El movimiento queda en la lista, pero el saldo de la cuenta no lo suma.

## What Changes

- El saldo de una cuenta suma todos los cobros, pagos y traslados, aunque lleguen a la vez.
- Confirmar un abono, anular un movimiento manual o anular un pago de préstamo solo se aplica una vez. La segunda petición recibe el 409 que ya existe.
- Préstamos, gastos fijos y alquileres se vuelven a leer después de esperar, también al consultarlos.

No cambian rutas, permisos, cálculos ni códigos de error.

Fuera de alcance:
- corregir solo los saldos ya guardados. Una cuenta afectada se reconoce porque su saldo no coincide con la suma de sus movimientos; la guía dirá cómo buscarla;
- otros cruces de gastos fijos y alquileres que halló la revisión: editar un gasto mientras se paga y agregar un cargo mientras se cobra la cuota;
- el orden en que se usan las cuentas y los demás choques de #46 y #52.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/cuentas-dinero`: saldo, abonos de tarjeta y anulaciones simultáneas.
- `tienda/prestamos`: anulaciones simultáneas de un pago.

## Impact

- Módulo `finanzas`: `LibroCuentas`, `CuentasServicio`, `PrestamosServicio`, `GastosFijosServicio` y `AlquileresServicio`. Ventas, compras y caja usan las cuentas a través de `LibroCuentas`, así que no cambian.
- Sin migraciones, rutas, permisos ni dependencias nuevas.
- Documentación: `backend/README.md` y `docs/seguridad/REGISTRO-AUDITORIA.md`.
