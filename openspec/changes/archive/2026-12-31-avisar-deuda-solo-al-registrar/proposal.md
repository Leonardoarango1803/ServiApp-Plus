# Avisar la deuda del personal solo al registrar

## Why

Si lo cargado al sueldo de una persona pasa de su próximo pago, el sistema lo avisa también en el cálculo previo. La revisión de seguridad de `permisos-ventas-y-aviso-deuda` mostró que, con ese cálculo, quien vende puede averiguar cuánto gana esa persona sin dejar rastro.

## What Changes

- El cálculo previo de una venta deja de traer `superaProximoPago`.
- El aviso sigue al registrar la venta y al anotar un consumo del personal.

El cajero se entera del aviso cuando la compra ya está cargada. Si la persona cambia de idea, la venta se anula.

## Capabilities

### Modified Capabilities

- `tienda/ventas`: el aviso de deuda del personal deja de aparecer antes de confirmar.

## Impact

- Módulo `ventas` y contrato del frontend, que todavía no usa el campo. Sin migraciones.
- Refs #26. Aprobado por el dueño el 2026-12-31.
