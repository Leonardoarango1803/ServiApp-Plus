# Proposal

## Why

Una persona limitada a una sede solo ve en las listas las cajas y los almacenes de su sede. Pero si usa el identificador de una caja, una sesión, un apartado, un almacén o un movimiento de otra sede, el sistema la deja usarlo: puede cerrar una caja ajena, vaciar un almacén o depositar en una cuenta de otra tienda. Es el issue #15, con 7 hallazgos medios y 4 bajos.

## What Changes

- **Leer** una sesión de caja de otra sede responde 404, como si no existiera.
- **Cambiar** algo de otra sede responde 403 `SEDE_NO_PERMITIDA` y no guarda nada: cajas, sesiones, apartados del fondo, almacenes y movimientos de inventario.
- Un depósito desde la caja o el fondo no puede ir a la cuenta de otra sede. Las cuentas de toda la empresa siguen sirviendo a todos.
- Un adelanto desde la caja no puede ir a nombre de un empleado de otra sede.
- Repetir una `Idempotency-Key` de inventario no muestra movimientos de otra sede.
- Quien tiene acceso a todas las sedes no nota ningún cambio.
- Cambiar la configuración de caja de toda la empresa o los niveles de ubicación exige acceso a todas las sedes. Lo decidió el dueño (ver design, D5).

Fuera de alcance:
- los pagos y depósitos que nacen en compras, finanzas y ventas: issues #12, #13 y #16;
- revertir a mano un movimiento que pertenece a una venta o una compra: issue #19. Tampoco cambia la reversión a mano del movimiento de un traslado.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/caja`: cajas, sesiones, depósitos, adelantos y configuración por sede.
- `tienda/fondo-guardado`: apartados y depósitos por sede.
- `tienda/almacenes-ubicaciones`: edición y estado de almacenes por sede, y niveles.
- `tienda/movimientos-inventario`: escrituras, reversiones y repeticiones por sede.

## Impact

- Módulos `caja`, `almacenes` e `inventario`; en `finanzas`, solo la validación de la cuenta de un depósito; en `personal`, solo la del empleado de un adelanto; en plataforma, los tres parámetros de caja.
- Las rutas y la forma de las respuestas no cambian. Hay respuestas 403 y 404 nuevas para quien no tiene la sede.
- Sin migraciones ni dependencias nuevas.
- Documentación: `backend/README.md`.
