# Proposal

## Why

Al terminar un contrato de alquiler, el sistema cobra completo el mes en que termina, aunque el espacio se use pocos días, y no devuelve lo pagado de más (issue #29). El dueño decidió el 2026-12-25 que al terminar se elige si el último mes se cobra completo o por días, y que lo pagado de más se devuelve junto con la garantía. El prototipo de Finanzas ya lo muestra así.

## What Changes

- La finalización recibe `ultimoMes`: `COMPLETO` o `PROPORCIONAL`. Si no se envía, es `COMPLETO` y todo funciona como hoy.
- **Por días:** la renta del mes de fin es la renta del mes por los días usados entre los días del mes, contando el día de fin. Si el contrato empezó ese mismo mes, se cuenta desde su inicio.
- **Meses posteriores ya pagados:** por días, su renta queda en cero y lo pagado se devuelve. Hoy se cobran completos.
- **Los cargos y la mora no se reparten:** la luz, el agua, los arbitrios y la mora ya generada se cobran completos, como en el prototipo.
- **Renta pagada de más:** cubre primero la deuda y los daños que la garantía no alcance, y el resto se devuelve. Funciona también en un contrato sin garantía y en los dos sentidos: se devuelve al inquilino o la devuelve el arrendador.
- **Dinero aparte de la garantía:** dos categorías de caja nuevas, "Devolución de alquiler" (egreso, GASTO) y "Alquiler devuelto" (ingreso, OTRO_INGRESO).
- **Historial:** guarda los días contados, la renta anterior, la nueva y lo devuelto.
- **Anulación:** un cobro o pago aplicado a un mes con renta pagada de más ya no se anula (409), porque esa renta ya se devolvió o se usó.

Fuera de alcance:
- repartir por días el primer mes de un contrato que empieza a mitad de mes;
- repartir por días los cargos y servicios;
- corregir el teléfono, la mora o la fecha de fin de un contrato vigente;
- deshacer la finalización de un contrato.

## Capabilities

### New Capabilities

### Modified Capabilities
- `tienda/alquileres`: elección del último mes al finalizar, devolución de la renta pagada de más y límite a la anulación de cobros.

## Impact

- `finanzas/servicio/AlquileresServicio` (finalización y anulación de pagos), `CuotasAlquiler` y `CalculoPeriodos`; `finanzas/datos/AlquilerCuota`.
- API: campo opcional `ultimoMes` en `POST /api/v1/alquileres/{id}/finalizacion`; `rentaCompleta` y `rentaDevuelta` en cada cuota del contrato. Sin rutas nuevas ni permisos nuevos: sigue pidiendo `FINANZAS:GESTIONAR`.
- Una migración de empresa (dos columnas y dos categorías) y una de control (las dos categorías en el catálogo global).
- Se programa sobre `limitar-finanzas-por-sede` (#13), que ya está en `main` de GitHub y cambió los mismos servicios.
- `backend/README.md` y `PROTOTYPE/diseno/08-finanzas/DISENO.md`.
