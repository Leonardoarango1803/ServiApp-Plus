# Proposal

## Why

En finanzas, casi todos los listados muestran solo las sedes de cada persona. Pero con el identificador de una cuenta de dinero, un préstamo, un gasto fijo o un alquiler de otra sede, el sistema deja verlo y cambiarlo. También deja mover dinero desde la cuenta de otra tienda, y los préstamos se listan y se suman sin mirar la sede. Es el issue #13, con 7 hallazgos medios y 4 bajos.

## What Changes

- **Leer** una cuenta, un préstamo, un gasto fijo o un alquiler de otra sede responde 404, como si no existiera.
- **Cambiar** algo de otra sede responde 403 `SEDE_NO_PERMITIDA` y no guarda nada. Incluye pagos, anulaciones, recibos, garantías, traslados, retiros, ajustes y liquidaciones de tarjeta.
- Ningún pago, cobro, traslado o desembolso usa la cuenta de dinero de una sede sin acceso para la persona.
- Los préstamos, sus vencimientos y sus intereses, las liquidaciones, los medios de pago y el neto de un local cuentan solo las sedes de la persona.
- Un préstamo no muestra los datos de una compra de otra sede, ni una compra los de un préstamo de otra sede.
- Repetir una `Idempotency-Key` no muestra pagos, préstamos ni contratos de otra sede.
- **Lo que es de toda la empresa** (decisión D5, confirmada por el dueño): crear, editar o desactivar una cuenta o un gasto fijo sin sede, y asociar un medio de pago para toda la empresa, exige acceso a todas las sedes. Usarlos sigue igual: pagar un gasto de la empresa o mover dinero de una cuenta de la empresa.
- Quien tiene acceso a todas las sedes no nota ningún cambio.

Fuera de alcance:
- los ingresos automáticos por ventas, cobros y reporte diario, que siguen la asociación configurada;
- las ventas, sus cobros y sus parámetros: issue #16.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/cuentas-dinero`: cuentas, movimientos, liquidaciones y medios de pago por sede.
- `tienda/prestamos`: préstamos, pagos, vencimientos e intereses por sede.
- `tienda/gastos-fijos`: gastos, obligaciones y pagos por sede.
- `tienda/alquileres`: contratos, cobros, garantías y neto por sede.
- `tienda/compras`: préstamos que se muestran con una compra.

## Impact

- Módulo `finanzas`; en `compras`, solo la consulta que usan los préstamos, que pasa a informar la sede de la compra.
- Las rutas y la forma de las respuestas no cambian. Hay respuestas 403 y 404 nuevas, y totales menores para quien no tiene todas las sedes.
- Sin migraciones ni dependencias nuevas.
- Documentación: `backend/README.md`.
