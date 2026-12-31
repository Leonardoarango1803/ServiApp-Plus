# Design

## Context

Leído en el código. "Sin revisar" quiere decir que basta el identificador y el permiso del módulo.

| Servicio | Operación | Hoy |
|---|---|---|
| `ConsumosPersonalServicio` | anular | sin revisar |
| `ReportesDiariosServicio` | corregir | sin revisar |
| `VentasServicio` | registrar con una clave repetida | devuelve la venta de cualquier sede |
| `CuentasCobrarServicio` | consultar y anular un cobro, clave repetida | sin revisar |
| `CuentasCobrarServicio` | cobrar | aplica el cobro a documentos de cualquier sede |
| `CuentasCobrarServicio` | estado de cuenta | suma todas las sedes |
| `ClientesServicio` | saldo en la ficha y la búsqueda | suma todas las sedes |
| `ModoVentas` y `ParametrosServicio` | modo de ventas sin sede | lo cambia cualquiera con el permiso |
| `PreciosServicio` | cancelar un cambio programado de una sede | sin revisar |
| `PromocionesServicio` | listar, consultar, editar, pausar, reanudar | sin revisar |
| `PromocionesServicio` | crear sin sede | alcanza a todas las sedes |
| `CampanasServicio` | cancelar, vincular promociones | cambia promociones de cualquier sede |
| `ResultadosCampanaServicio` | resultados | suma todas las sedes |
| `SimulacionServicio` | promoción, campaña, precio y aumento aprendido | leen ventas de todas las sedes |
| `EscenariosServicio` | consultar, exportar, comparar, eliminar | sin revisar; muestran y comparan ventas de todas las sedes |
| `VentasApiServicio` | resumen del cliente para la mesa de ayuda | últimas ventas y saldo de todas las sedes |

El detalle, la anulación y la devolución de una venta, los listados de ventas, la antigüedad de la deuda, los precios por sede, los lotes y la rentabilidad ya revisan la sede.

## Goals / Non-Goals

**Goals:** aplicar aquí la regla de sede de #9, #12, #13, #14 y #15, con una prueba por caso.

**Non-Goals:** repartir los clientes por sede; cambiar quién edita el precio base, los márgenes o los cupones; revisar la tienda web.

## Decisions

### D1. La sede se revisa primero

Cada operación por id carga el registro (bloqueado si va a cambiarlo) y revisa su sede antes que el estado y los datos. Leer usa `visible` → 404; escribir usa `resolver` → 403. No se usa `resolverParaEscribir` en registros ya creados: quien tiene todas las sedes debe poder corregir lo de una sede cerrada. La anulación de una venta conserva la regla que ya tiene.

### D2. Repetir una clave

Si la venta o el cobro guardado con esa clave es de otra sede, responde 403 sin mostrarlo. Si es visible, se devuelve igual que hoy.

### D3. Deuda de un cliente en varias sedes (confirmada por el dueño)

El cliente es de toda la empresa. Su saldo y su estado de cuenta, incluido el saldo inicial, cuentan solo los documentos de las sedes de la persona, igual que la deuda con un proveedor desde #12.

**Cobrar.** Hoy un cobro sin documentos indicados paga los más antiguos del cliente, aunque sean de otra tienda. **Propuesta:** quien no tiene todas las sedes cobra solo los documentos de las suyas. Uno de otra sede responde como si no fuera del cliente, y el tope del cobro es la deuda que la persona ve.

**Alternativa:** dejar que cualquier tienda cobre toda la deuda del cliente. Es más cómodo si los clientes pagan donde les queda cerca, pero cada tienda vería y cambiaría la deuda de las demás.

**Un cobro que toca dos sedes**, hecho por quien tiene todas o antes de este cambio:
- en el estado de cuenta aparece por la parte que pagó documentos de las sedes de la persona, para que el saldo cuadre;
- su detalle no muestra la venta de un documento de otra sede, solo el monto;
- anularlo exige acceso a la sede del cobro y a las de sus documentos.

**Límite de crédito.** Es de toda la empresa y se sigue comprobando contra la deuda total. Si una venta lo supera, el error dice cuánto queda disponible, pero solo muestra el saldo total a quien tiene todas las sedes.

### D4. Ventas que leen otros módulos

`VentasApi.lineasVendidas` filtra por las sedes de la persona. Así, campañas, simulaciones y rentabilidad usan la misma regla y ninguna puede olvidarla. Un proceso sin usuario no se limita.

El resumen del cliente para la mesa de ayuda filtra las últimas ventas antes de tomar las cinco, y muestra el saldo de D3.

**Escenarios guardados.** El resultado guarda cifras de ventas, así que el escenario recuerda sus sedes (vacío = todas). Lo ve, lo exporta y lo elimina quien tiene acceso a todas ellas; para los demás no existe. La comparación con lo real usa esas mismas sedes; si no, compararía lo estimado para una tienda con lo vendido en todas. Los escenarios anteriores quedan como de todas las sedes, porque así se calcularon. Los ve quien tiene asignadas todas las sedes que existen, aunque no tenga el permiso: así, en una empresa de una sola tienda nadie pierde los suyos.

### D5. Lo que es de toda la empresa (confirmada por el dueño)

**Propuesta:** exigen `CONFIGURACION:TODAS_LAS_SEDES`:
- cambiar el modo de ventas sin indicar sede, por su ruta o por la de parámetros. La regla va en `ParametrosServicio.establecer`, donde ya está la de caja;
- crear, editar, pausar o reanudar una promoción sin sede, o quitarle las sedes.

Es lo que el dueño decidió para la caja, los almacenes, los puestos, los turnos y las finanzas. Una tienda todavía puede crear promociones para su propia sede.

**Lo que no se incluye:** el precio base, los márgenes, los cupones y los datos de una campaña también valen para todas las tiendas. Pero los márgenes, los cupones y las campañas no se pueden limitar a una sede, así que exigir todas las sedes le quitaría esa tarea por completo a quien hoy la hace con su permiso. El precio base sí tiene alternativa, el precio por sede, y se puede sumar después si el dueño lo pide.

### D6. Promociones y campañas

- **Promoción visible:** la que no tiene sede o tiene alguna de las sedes de la persona. Cambiarla exige acceso a todas sus sedes, las actuales y las nuevas. Indicar una sede sin acceso responde 403; hoy dice que la sede no existe.
- **Campaña:** muestra solo las promociones visibles. Al editarla, las que la persona no ve se conservan aunque no las envíe. Vincular o desvincular una promoción exige poder cambiarla. Cancelar la campaña pausa sus promociones, así que exige poder cambiarlas todas; si no, no se cancela nada.

## Risks / Trade-offs

- **[Riesgo]** Una tienda que hoy cobra la deuda de otra dejará de poder. → Es la decisión D3; quien tiene todas las sedes puede hacerlo.
- **[Riesgo]** Dos personas verán saldos distintos del mismo cliente. → Se documenta en el README.
- **[Riesgo]** Quien guardó un escenario sin tener todas las sedes dejará de verlo. → Puede volver a simularlo; el dueño lo conserva.
- **[Riesgo]** El saldo por sede agrega una suma a la búsqueda de clientes. → Una sola consulta agrupada, y solo para quien no tiene todas las sedes.
- **[Riesgo]** Los hallazgos se dedujeron del código, no del informe privado. → El dueño los contrasta.

## Migration Plan

Una migración agrega las sedes al escenario guardado, sin tocar los datos existentes. Para volver atrás basta revertir el código: la columna nueva no estorba.

## Open Questions

Ninguna. El dueño confirmó D3 y D5 el 2026-12-26. Si después quiere cambiarlas, cada una está en un solo lugar:

- cobrar solo la deuda de las sedes propias: `CuentasCobrarServicio.cobrable`;
- el modo de ventas de toda la empresa: la lista `DE_EMPRESA` de `ParametrosServicio`;
- las promociones de toda la empresa: el primer bloque de `PromocionesServicio.exigirCambio`.
