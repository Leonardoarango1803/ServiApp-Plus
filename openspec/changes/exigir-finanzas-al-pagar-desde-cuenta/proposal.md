# Propuesta: Exigir el permiso de finanzas al pagar desde una cuenta

## Why

Una compra o un abono a un proveedor se puede pagar desde una cuenta de dinero con solo el permiso de compras. Pagar desde el fondo sí exige `CAJA:OPERAR`. Quien registra compras puede así sacar dinero del banco de la empresa sin tener a su cargo las finanzas (issue #44).

El dueño decidió el 2026-12-25 que pagar desde una cuenta exija `FINANZAS:OPERAR`. `limitar-compras-por-sede` (#12) limitó la cuenta por sede, pero no por permiso.

## What Changes

- **BREAKING**: registrar una compra o un abono con origen `CUENTA` exige además `FINANZAS:OPERAR`. Sin él responde 403 `PERMISO_REQUERIDO`, no sale dinero y no se guarda nada.
- Se sigue aceptando una cuenta de toda la empresa o de cualquier sede de la persona, como ya hace #12.
- Pagar desde la caja, el fondo o un medio externo no cambia.
- Anular una compra o un abono pagado desde una cuenta tampoco cambia: devuelve el dinero a la cuenta de donde salió y pide los permisos de hoy.

Fuera de alcance:
- cambiar los roles que ya existen: cada empresa decide a quién le da el permiso;
- los gastos de recepción, que no se pagan desde una cuenta;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/compras`: permiso para pagar una compra desde una cuenta.
- `tienda/cuentas-por-pagar`: permiso para un abono desde una cuenta.

## Impact

- **Backend:** `SoporteCompras.validarPago`, por donde pasan los dos pagos.
- **API:** las mismas rutas y datos, con un 403 nuevo.
- **Personas:** quien hoy paga desde una cuenta solo con permisos de compras dejará de poder hacerlo hasta que se le dé `FINANZAS:OPERAR`. Ese permiso también deja registrar movimientos manuales, traslados entre cuentas y retiros.
- **Base de datos:** sin migraciones.
- **Otros cambios:** se programa sobre `main` de GitHub, que ya incluye #12.
- **Issue:** #44.
