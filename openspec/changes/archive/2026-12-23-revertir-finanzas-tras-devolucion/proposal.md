# Proposal

## Why

Si una venta se pagó con un medio que entra a una cuenta de Finanzas (por ejemplo Yape), luego tuvo una devolución parcial reembolsada en efectivo y después se anula, Finanzas revierte el ingreso **completo** de esa cuenta. La caja ya entregó una parte en efectivo, así que ese monto sale dos veces y el saldo de la cuenta queda por debajo de lo real. Es el issue #2, un límite anotado en `facturacion-electronica-sunat`.

## What Changes

- **Anulación de una venta con devoluciones.** Finanzas revierte, por cada medio, solo lo que queda después de restar lo ya reembolsado en efectivo. Para repartirlo usa el mismo orden que la caja al anular:
  1. primero se descuenta de los medios de efectivo;
  2. luego de los demás medios, salvo los a cuenta y los en línea, en el orden de los pagos.
- **Reversión parcial.** Si a un medio le queda un monto menor que su ingreso, la reversión es por ese monto, en la misma cuenta y con la referencia a la venta. En una cuenta TARJETA baja lo por liquidar del grupo como hoy. Si al medio no le queda nada, su cuenta no se mueve.
- **Sin devoluciones no cambia nada.** La anulación sigue revirtiendo el ingreso completo de cada cuenta.
- **Contrato de la API.** No es **BREAKING**: no cambian rutas ni respuestas. Solo cambian los saldos de las cuentas tras anular una venta con devoluciones en efectivo.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/cuentas-dinero`: nuevo requisito "Reversión de una venta con devoluciones".

## Impact

- **`compartido`**: `MovimientosCuentas` gana una reversión con tope por medio de pago.
- **`tienda/finanzas`**: `CuentasAutomaticasServicio` y `LibroCuentas` hacen la reversión por un monto menor al del movimiento, también en cuentas TARJETA.
- **`tienda/ventas`**: `VentasServicio.anular` pasa a Finanzas el resto por medio que ya calcula para la caja (`menosReembolsado`).
- **Pruebas**: escenarios de integración para Yape, pago mixto efectivo + Yape y tarjeta.
- **Datos ya registrados**: no se corrigen. Una anulación anterior a este cambio que ya revirtió de más se ajusta a mano con el ajuste al saldo del extracto.
