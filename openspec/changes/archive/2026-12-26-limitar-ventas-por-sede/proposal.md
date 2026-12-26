# Proposal

## Why

Ventas, precios, simuladores y mesa de ayuda ya filtran casi todos sus listados por sede. Pero con el identificador de un cobro, un consumo del personal o un reporte diario de otra sede, el sistema deja cambiarlo. Además, el estado de cuenta de un cliente, los resultados de una campaña, las simulaciones y la ficha de un contacto suman o muestran las ventas de todas las tiendas. Es el issue #16, con 6 hallazgos medios y 6 bajos.

## What Changes

- **Cambiar** algo de otra sede responde 403 `SEDE_NO_PERMITIDA` y no guarda nada: anular un cobro o un consumo del personal, corregir un reporte diario, cancelar un precio programado de otra sede.
- **Leer** un cobro de otra sede responde 404, como si no existiera.
- El estado de cuenta y el saldo de un cliente, los resultados de una campaña, las simulaciones y las últimas ventas de un contacto cuentan solo las sedes de la persona.
- Repetir una `Idempotency-Key` no muestra ventas ni cobros de otra sede.
- **Cobros de una deuda de otra sede** (decisión D3, confirmada por el dueño): quien no tiene todas las sedes cobra solo los documentos de las suyas.
- **Lo que es de toda la empresa** (decisión D5, confirmada por el dueño): cambiar el modo de ventas de toda la empresa, y crear, editar, pausar o reanudar una promoción sin sede, exige acceso a todas las sedes.
- Una promoción de otra sede no se ve ni se cambia; cancelar una campaña exige acceso a las sedes de sus promociones.
- Un escenario guardado del simulador recuerda con qué sedes se calculó. Solo lo ve quien tiene acceso a todas ellas.
- Quien tiene acceso a todas las sedes no nota ningún cambio.

Fuera de alcance:
- el precio base, los márgenes, los cupones y los datos de una campaña, que no tienen sede y siguen pidiendo solo su permiso;
- los pedidos de la tienda web que muestra la ficha de un contacto;
- el empleado de otra sede en una venta o un consumo del personal;
- el stock total que muestra la simulación de un precio, que es de inventario (#38 a #41).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/ventas`: consumos, reportes diarios, clave repetida y modo de ventas por sede.
- `tienda/cuentas-por-cobrar`: cobros, estado de cuenta y saldo del cliente por sede.
- `tienda/precios`: cancelación de un cambio programado de una sede.
- `tienda/promociones`: promociones de otra sede y de toda la empresa.
- `tienda/campanas`: resultados y promociones de la campaña por sede.
- `tienda/simuladores`: ventas que usan las simulaciones.
- `tienda/escenarios-simulacion`: sedes de un escenario guardado.
- `tienda/conversaciones`: ventas y saldo en la ficha del contacto.

## Impact

- Módulos `ventas`, `precios`, `simuladores` y `mesaayuda`; en `plataforma`, solo el parámetro del modo de ventas.
- Las rutas y la forma de las respuestas no cambian. Hay respuestas 403 y 404 nuevas, y totales menores para quien no tiene todas las sedes.
- Una migración: las sedes de cada escenario guardado. Los que ya existen quedan como calculados con todas.
- Sin dependencias nuevas.
- Documentación: `backend/README.md`.
