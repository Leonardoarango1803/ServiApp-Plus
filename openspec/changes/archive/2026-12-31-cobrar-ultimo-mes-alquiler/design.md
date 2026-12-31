# Design

## Context

`AlquileresServicio.finalizar` fija el fin, quita las cuotas posteriores sin pagos, actualiza la mora a hoy y liquida la garantía: deuda, daños y resto. La liquidación solo ocurre si hay garantía. La cuota del mes de fin conserva su renta completa, y una cuota posterior con pagos también.

Cada cobro mueve el dinero por categoría y guarda qué pagó de cada cuota. `anularPago` revierte esos movimientos y resta lo aplicado, incluso en un contrato FINALIZADO.

Las cuotas son por mes calendario. El primer mes se cobra completo aunque el contrato empiece a mitad de mes.

## Goals / Non-Goals

**Goals:**
- Cobrar los días usados del último mes y devolver lo pagado de más, sin mezclarlo con la garantía.
- No cambiar nada para quien no envía `ultimoMes`.

**Non-Goals:**
- Repartir cargos, servicios o el primer mes por días.
- Deshacer una finalización.

## Decisions

### D1. `COMPLETO` o `PROPORCIONAL`, con `COMPLETO` por defecto
Son los nombres que ya usa el interés del último período en préstamos. Otro valor da 400 en `ultimoMes`.
Descartado: hacerlo obligatorio. Rompería a quien ya llama a la finalización.

### D2. Cálculo de los días
`renta × días usados ÷ días del mes`, a dos decimales con redondeo HALF_UP. Los días van del primero del mes, o del inicio del contrato si cae en ese mes, hasta el fin, los dos incluidos. Los días del mes son los del calendario: 28, 29, 30 o 31. La función va en `CalculoPeriodos`, sin base de datos, para probarla sola.
La renta es la vigente en ese mes. Si la cuota del mes de fin aún no existe, se crea con `cuotaDelMes` antes de calcular.
Descartado: meses de 30 días. No coincide con el prototipo y un mes de 31 días completos no daría la renta entera.

### D3. Meses posteriores con pagos
Las cuotas posteriores sin pagos se quitan, como hoy. Con `PROPORCIONAL`, una posterior con pagos se queda con renta 0, porque tuvo 0 días de uso. Sus cargos siguen. El prototipo la deja completa; se ajusta al programar.
Con `COMPLETO` no cambia nada, para no alterar a quien no usa la opción.

### D4. Los cargos y la mora se quedan completos
Un recibo ya mide el consumo real y la mora es por un atraso que ya ocurrió. Es lo que muestra el prototipo. Si el dueño quiere perdonar la mora, la condona antes de terminar.
La mora se calcula a hoy antes de bajar la renta. Si con la renta nueva la cuota ya no debe renta ni cargos, su mora se deja fija (`mora_fijada`). Si no, el siguiente cálculo la pondría en 0.

### D5. Columnas en la cuota
`alquiler_cuota` suma `renta_completa` (nula si no se ajustó) y `renta_devuelta` (0 por defecto). Al ajustar:
- `renta` pasa al monto por días, así que la deuda, los vencimientos y el neto del local salen bien sin tocarlos;
- si `pagado_renta` supera la renta nueva, la diferencia va a `renta_devuelta` y `pagado_renta` baja a la renta nueva.
Las aplicaciones de los cobros no se editan: siguen contando lo que se cobró ese día.
Descartado: calcularlo al consultar. El historial cambiaría si luego cambia la regla.

### D6. Orden de la liquidación
Hay dos fuentes: la garantía y la renta pagada de más. Primero se usa la garantía y después la renta.
1. Deuda pendiente, con un cobro o pago compensado por cada fuente usada.
2. Daños. Si superan lo que queda de las dos fuentes, 400 en `danos`, como hoy.
3. Resto: cada fuente devuelve lo suyo en su propio movimiento.

Cada cobro compensado usa `con_garantia = true`, que ya impide anularlo; el de la renta lleva la referencia "Renta pagada de más". Se pide `origen` si hay garantía o renta pagada de más. En la caja se registra primero lo que entra, como hoy. Todo va en la misma transacción: si no alcanza el efectivo, no cambia nada.
Descartado: devolver la renta aunque quede deuda. La tienda entregaría dinero a quien todavía le debe.

### D7. Categorías nuevas
- `DEVOLUCION_ALQUILER`, egreso, GASTO, de sistema: lo que la tienda devuelve en un COBRADO.
- `ALQUILER_DEVUELTO`, ingreso, OTRO_INGRESO, de sistema: lo que el arrendador devuelve en un PAGADO.

Así el resultado del período queda bien: 600.00 cobrados y 300.00 devueltos dan 300.00. Los movimientos llevan la referencia al contrato.
Descartado: FINANCIAMIENTO, porque el alquiler devuelto seguiría contado como ganancia. Descartado: un egreso OTRO_INGRESO, porque las naturalezas de egreso no lo permiten y habría que cambiar la caja y sus reportes.

### D8. Anulación
Si el cobro o pago tiene una aplicación de RENTA en una cuota con `renta_devuelta` mayor que cero, `anularPago` responde 409 antes de mover dinero. Si no, el mismo dinero se devolvería dos veces.
Un cobro del último mes sin renta de más sí se anula: la deuda vuelve sobre la renta por días. El issue pedía bloquearlo siempre, pero eso impediría corregir un Yape que no llegó.

### D9. Historial
Un evento `ULTIMO_MES` por cuota ajustada, con el monto nuevo y un detalle como "2027-02: 14 de 28 días, de 600.00 a 300.00; pagado de más 300.00". El evento `FINALIZACION` suma cuánto se usó y cuánto se devolvió.

## Risks / Trade-offs

- [La pantalla muestra el monto antes de confirmar y lo calcula ella] → la regla de D2 queda en la especificación con ejemplos, y la respuesta trae el monto definitivo.
- [Terminar por días no se puede deshacer] → el mismo límite de hoy; la pantalla muestra el resultado antes de confirmar.
- [El mismo servicio cambió en `limitar-finanzas-por-sede`] → se programa sobre ese cambio, que ya está en `main` de GitHub.

## Migration Plan

- Migración de empresa con el número que siga: `renta_completa`, `renta_devuelta` y las dos categorías, copiadas como en `V1_20`. Las cuotas existentes quedan sin ajuste.
- Migración de control con las dos categorías en el catálogo global, para las empresas nuevas.
- Los contratos ya finalizados no cambian.
- Volver atrás: el código anterior ignora las columnas y las categorías nuevas.
