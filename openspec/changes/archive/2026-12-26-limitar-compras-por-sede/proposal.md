# Proposal

## Why

Los listados de compras ya muestran solo las sedes de cada persona. Pero con el identificador de una compra, un pedido, una recepción, un abono o un adjunto de otra sede, el sistema deja verlo y cambiarlo. El estado de cuenta de un proveedor y su historial de costos mezclan además todas las sedes, y un pago puede salir de la cuenta de dinero de otra tienda. Es el issue #12, con 7 hallazgos medios y 4 bajos.

## What Changes

- **Leer** una compra, pedido, recepción, abono o adjunto de otra sede responde 404, como si no existiera.
- **Cambiar** algo de otra sede responde 403 `SEDE_NO_PERMITIDA` y no guarda nada.
- El estado de cuenta, la deuda de cada proveedor y el historial de costos cuentan solo las sedes de la persona.
- Un pago de compra o un abono no puede salir de la cuenta de dinero de una sede sin acceso para la persona. Las cuentas de toda la empresa siguen sirviendo a todos.
- Un gasto de recepción no puede ir a nombre de un empleado de una sede sin acceso para la persona, ni de uno cesado o inexistente.
- Repetir una `Idempotency-Key` no muestra compras ni abonos de otra sede.
- Quien tiene acceso a todas las sedes no nota ningún cambio, salvo que un gasto ya no admite a un empleado cesado o inexistente.

Fuera de alcance:
- los datos de un proveedor, que son de toda la empresa: los edita quien tiene `COMPRAS:GESTIONAR`, como hoy;
- los préstamos vinculados a una compra y los demás movimientos de cuentas: issue #13.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/compras`: compras, pagos y adjuntos por sede.
- `tienda/pedidos-compra`: pedidos, líneas y trazabilidad por sede.
- `tienda/recepcion-mercaderia`: recepciones y sus gastos por sede.
- `tienda/cuentas-por-pagar`: abonos, estado de cuenta y deuda por sede.
- `tienda/proveedores`: deuda e historial de costos por sede.

## Impact

- Módulo `compras`; en `finanzas`, solo la validación de la cuenta que paga.
- Las rutas y la forma de las respuestas no cambian. Hay respuestas 403 y 404 nuevas, y totales menores para quien no tiene todas las sedes.
- Sin migraciones ni dependencias nuevas.
- Documentación: `backend/README.md`.
