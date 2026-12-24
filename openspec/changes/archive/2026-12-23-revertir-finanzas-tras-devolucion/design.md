# Design

## Context

- **Ingreso de una venta.** Al vender, `VentasServicio` agrupa los pagos por medio y llama a `MovimientosCuentas.entradas`. `CuentasAutomaticasServicio` registra un ingreso por medio con cuenta asociada, con origen `VENTA` y la referencia a la venta. En una cuenta TARJETA el ingreso queda por liquidar en el grupo de su fecha.
- **Devolución parcial.** `DevolucionesServicio.devolver` reembolsa primero el documento por cobrar y el resto en efectivo desde la caja, salvo que la venta se haya pagado en línea. A Finanzas no le avisa nada: el dinero sale de la caja, no de la cuenta.
- **Anulación.** `VentasServicio.anular` ya calcula para la caja el resto por medio con `menosReembolsado(pagados, yaReembolsado)`. Lo reembolsado se descuenta primero de los medios de efectivo y luego de los demás medios, salvo los a cuenta y los en línea, en el orden de los pagos.
  - Después llama a `MovimientosCuentas.revertir("VENTA", id, "ANULACION_VENTA", motivo)`, que revierte completos todos los movimientos vigentes de la venta.
  - Ahí está el error: lo reembolsado en efectivo sale dos veces.
- **Reversión en el libro.** `LibroCuentas.revertir(o, origen, motivo)` registra un movimiento contrario por el monto completo, con `revierteId`, y marca el original `revertido`. En TARJETA ajusta el grupo pendiente, o el grupo pendiente de hoy si el original ya se liquidó.

## Goals / Non-Goals

**Goals:**
- Que tras anular una venta con devoluciones en efectivo, la caja y las cuentas sumen lo mismo que el cliente pagó menos lo que recibió.
- Usar el mismo reparto por medio en la caja y en Finanzas, para que nunca difieran.

**Non-Goals:**
- Corregir anulaciones ya registradas: se ajustan a mano con el ajuste al saldo del extracto.
- Mover a Finanzas el reembolso en efectivo de la devolución: ese dinero sale de la caja.
- Los cobros de cuentas por cobrar, que tienen su propia anulación.

## Decisions

### D1. Finanzas recibe el tope por medio desde Ventas

`MovimientosCuentas` gana `revertir(origen, referenciaId, origenReversion, motivo, Map<String, BigDecimal> topes)`. Para cada movimiento vigente, revierte como mucho el tope de su medio, y el tope se consume a medida que revierte. Un medio que no está en el mapa no se revierte. La firma de cuatro argumentos sigue igual y revierte todo.

Así Ventas decide el reparto, que ya calcula para la caja, y Finanzas no tiene que conocer las devoluciones.

*Alternativa descartada:* que Finanzas lea las devoluciones de la venta. Crea una dependencia de Finanzas hacia Ventas y duplica el reparto.

### D2. Solo con devoluciones se pasa el tope

`anular` usa la firma con topes solo si la venta tuvo devoluciones con efectivo mayor que cero. Si no, llama a la firma de siempre. El camino sin devoluciones queda idéntico y las pruebas actuales lo cubren.

### D3. Reversión parcial en el libro

`LibroCuentas.revertir` recibe el monto a revertir. Con el monto completo hace lo mismo que hoy. Con un monto menor registra el movimiento contrario solo por ese monto, con el mismo `revierteId`, y también marca el original `revertido`. La venta queda ANULADA y nada más puede revertir ese movimiento, así que una anulación manual posterior no debe volver a revertirlo.

En TARJETA el grupo baja solo en ese monto. Con tope cero no se registra nada y el original queda como está: el dinero sí se quedó en la cuenta, porque el cliente recibió efectivo en su lugar.

### D4. Varios movimientos del mismo medio

Hoy hay un movimiento por medio y venta, porque `entradas` recibe los pagos agrupados. Igual, el tope se consume en orden de registro, para que la regla siga valiendo si algún día hay más de uno.

## Risks / Trade-offs

- **[Ingreso que queda con el original marcado `revertido` y una reversión menor]** → En el listado de movimientos se ve el monto de la reversión. Se documenta en el README.
- **[El orden del reparto es una convención]** → Es la misma que ya usa la caja desde `facturacion-electronica-sunat`. El spec la escribe para que no cambie sin querer.

## Migration Plan

No hay migración de datos ni de esquema. Se despliega con el resto del backend. Para revertir, se vuelve a la versión anterior: los movimientos registrados siguen siendo válidos.

## Open Questions

Ninguna.
