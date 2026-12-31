# Proposal

## Why

Si una caja se cierra justo mientras entra una venta, el dinero de esa venta puede quedar anotado en la sesión ya cerrada, fuera del arqueo (issue #51). La especificación dice que una sesión cerrada no recibe movimientos, y así se cumple cuando las dos operaciones no coinciden.

La operación busca la sesión abierta, espera a que termine el cierre y no vuelve a mirar si sigue abierta. Se ve al leer el código y todavía no se ha reproducido. Afecta a todo lo que otros módulos registran en la caja: ventas, anulaciones, devoluciones, cobros, compras, planilla, préstamos, gastos fijos, alquileres y retiros de una cuenta.

## What Changes

- Una operación que llega mientras se cierra su caja se rechaza con el 409 que ya existe para ese caso. No queda nada a medias: ni la venta, ni el stock, ni la deuda.
- Al repetirla se aplican las reglas de siempre: va a otra sesión abierta, queda sin caja o se rechaza si la sede exige caja.
- Si la operación llegó primero, el cierre la espera y la cuenta en el arqueo.

No cambian rutas, permisos, montos ni códigos de error.

Fuera de alcance:
- corregir arqueos ya guardados. Se pueden buscar: son sesiones cerradas con movimientos posteriores a la hora de cierre, sin contar el guardado del propio cierre;
- repetir sola la operación rechazada;
- los choques entre la caja y las cuentas de dinero (#52).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/caja`: operaciones de otros módulos que coinciden con el cierre.

## Impact

- Módulo `caja`: `SesionesServicio.bloquearAbierta` y `RegistroCajaServicio.registrar`. Los demás módulos no cambian.
- Sin migraciones, rutas, permisos ni dependencias nuevas.
- `proteger-arqueo-y-fondo` también cambia `SesionesServicio`. No se contradicen: su conteo usará la sesión ya releída. No conviene programarlos a la vez.
- Documentación: `backend/README.md` y `docs/seguridad/REGISTRO-AUDITORIA.md`.
