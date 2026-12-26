# Proposal

## Why

Si dos personas trabajan a la vez sobre el mismo gasto fijo o el mismo alquiler, una puede borrar el pago que la otra acaba de registrar (issue #53). La obligación o la cuota vuelve a aparecer pendiente y se puede cobrar o pagar otra vez.

Se probó con dos peticiones simultáneas:

| Coinciden | Debía quedar | Quedó |
|---|---|---|
| Pagar una obligación de 100.00 y editar su gasto | Pagado 100.00 | Pagado 0.00 |
| Cobrar una cuota con renta de 300.00 y agregarle un cargo | Renta pagada 300.00 | Renta pagada 0.00 |
| Cobrar esa cuota y repetir un cobro anterior con la misma clave | Renta pagada 300.00 | Renta pagada 0.00 |
| Corregir un recibo de 100.00 a 200.00 y cobrar su parte del 50 % (#46) | Cargo de 100.00 | Cargo de 50.00 |
| Cobrar una cuota y quitar uno de sus cargos (#46) | Aviso de que ya tiene pagos | Aviso genérico; no se pierde nada |
| Desactivar una cuenta y vender 40.00 con su medio de pago | Cuenta inactiva en 0.00 | Cuenta inactiva con 40.00 |

## What Changes

- Las operaciones de gastos fijos y alquileres de una empresa pasan de una en una. La que llega segunda espera, normalmente una fracción de segundo, y trabaja con lo que dejó la primera.
- Una venta o un cobro que coincide con la desactivación de su cuenta se registra igual, pero no mueve esa cuenta. Es lo mismo que pasa hoy un instante después de desactivarla.
- La guía suma consultas para encontrar obligaciones y cuotas que perdieron un pago.

No cambian rutas, permisos, cálculos ni códigos de error.

Fuera de alcance:
- corregir solos los datos ya guardados;
- lo que queda de #46: el orden en que se usan las cuentas, los préstamos bloqueados sin un orden fijo y la cuenta de abono desactivada.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/gastos-fijos`: operaciones simultáneas sobre un gasto y sus obligaciones.
- `tienda/alquileres`: operaciones simultáneas sobre un contrato.
- `tienda/cuentas-dinero`: cobro que coincide con la desactivación de su cuenta.

## Impact

- Módulo `finanzas`: `GastosFijosServicio`, `AlquileresServicio` y `CuentasAutomaticasServicio`.
- Sin migraciones, rutas, permisos ni dependencias nuevas.
- `cobrar-ultimo-mes-alquiler` (#29) también cambia `AlquileresServicio`. No se contradicen, pero no conviene programarlos a la vez.
- Documentación: `backend/README.md` y `docs/seguridad/REGISTRO-AUDITORIA.md`.
