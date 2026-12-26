# Design

## Context

Leído en el código del módulo `finanzas`. "Sin revisar" quiere decir que basta el identificador y el permiso del módulo.

| Servicio | Operación | Hoy |
|---|---|---|
| `CuentasServicio` | detalle, movimientos | sin revisar |
| `CuentasServicio` | editar, activar, movimiento manual y su anulación, ajuste | sin revisar |
| `CuentasServicio` | traslado, retiro, cuenta de abono de una tarjeta | acepta cuentas de cualquier sede |
| `CuentasServicio` | medios de pago: listar | muestra los de todas las sedes |
| `CuentasServicio` | medios de pago: asociar | revisa la sede indicada, no la de la cuenta |
| `CuentasServicio` | liquidaciones: listar, confirmar | sin revisar |
| `PrestamosServicio` | detalle y todas las operaciones por id, clave repetida | sin revisar |
| `PrestamosServicio` | lista, vencimientos, intereses | suman todas las sedes |
| `PrestamosServicio` | compras vinculadas a un préstamo, préstamos de una compra | muestran datos de cualquier sede |
| `GastosFijosServicio` | detalle, obligaciones, editar, activar, recibo, omisión, reapertura | sin revisar |
| `GastosFijosServicio` | pagar | revisa la sede del dinero, no la del gasto |
| `GastosFijosServicio` | anular pago, clave repetida | sin revisar |
| `AlquileresServicio` | detalle y todas las operaciones por id, cuota, cargo o pago, clave repetida | revisa a veces la sede del dinero, no la del contrato |
| `AlquileresServicio` | contrato del local, gastos que se reparten, neto | aceptan o suman los de cualquier sede |
| `DineroFinanzas` | pago o cobro con una cuenta | acepta la cuenta de cualquier sede |

La lista de cuentas, la posición de dinero, y los listados, vencimientos y resumen de gastos y alquileres ya filtran.

## Goals / Non-Goals

**Goals:** aplicar a finanzas la regla de sede de #9, #12, #14 y #15, con una prueba por caso.

**Non-Goals:** cambiar a qué cuenta va cada venta; revisar ventas (#16); separar las cuentas de la empresa en la posición de dinero.

## Decisions

### D1. La sede se revisa primero

Cada operación por id carga el registro (bloqueado si va a cambiarlo) y revisa su sede antes que el estado y los datos. Leer usa `visible` → 404; escribir usa `resolver` → 403. No se usa `resolverParaEscribir` en registros ya creados: quien tiene todas las sedes debe poder anular o corregir lo pendiente de una sede cerrada. Pagar un gasto, o cobrar o pagar un alquiler, de una sede cerrada sigue pidiendo indicar otra sede de donde sale o a donde entra el dinero.

Una obligación usa la sede de su gasto; una cuota, un cargo o un pago de alquiler, la de su contrato; un movimiento o una liquidación, la de su cuenta. Pagar un gasto o un alquiler con dinero de otra sede sigue permitido si la persona tiene acceso a las dos. Anular ese pago exige también las dos.

### D2. Repetir una clave

Si lo guardado con esa clave es de otra sede, responde 403 sin mostrarlo. Si es visible, se devuelve igual que hoy.

### D3. Cuentas que mueven dinero

`DineroFinanzas.mover`, por donde pasan préstamos, gastos y alquileres, revisa la sede de la cuenta justo antes de usarla. El traslado revisa las dos cuentas ya bloqueadas, en el mismo orden que hoy. La cuenta sin sede sirve a todos.

Anular devuelve el dinero a la cuenta de donde salió, aunque sea de otra sede: es la reversión de algo permitido en su momento. Confirmar una liquidación exige acceso a la sede del POS; la cuenta de banco que recibe ya la fijó quien configuró el POS.

### D4. Datos cruzados

- **Préstamo con una compra de otra sede:** vincularla responde como si la compra no existiera. Si ya está vinculada por alguien con más acceso, se muestra solo el monto asignado, sin fecha, total ni proveedor, para que lo disponible del préstamo cuadre.
- **Compra con un préstamo de otra sede:** ese préstamo no aparece en el detalle de la compra.
- **Alquiler:** un contrato de local o un gasto fijo de otra sede responde como inexistente al elegirlo. Un gasto de otra sede que ya se repartía se conserva al guardar la lista si se envía igual, sin recalcular sus cargos; cambiar su reparto responde como si no existiera. El neto suma solo los subarriendos de las sedes de la persona.

### D5. Lo que es de toda la empresa

Una cuenta, un gasto fijo o un medio de pago puede no tener sede: vale para todas. Hoy lo cambia cualquiera con `FINANZAS:GESTIONAR`, aunque tenga una sola sede.

El dueño confirmó el 26 de diciembre de 2026 (UTC) que crear, editar, activar o desactivar una cuenta o un gasto fijo sin sede, quitarle o ponerle la sede, y asociar un medio de pago para toda la empresa exige `CONFIGURACION:TODAS_LAS_SEDES`. Es lo que el dueño decidió para la caja, los almacenes, los puestos y los turnos.

**Usarlos no cambia:** pagar un gasto de la empresa, registrar su recibo, u operar una cuenta de la empresa sigue pidiendo solo el permiso de finanzas. Si no, una tienda no podría pagar desde la cuenta común.

**Alternativa descartada:** dejar la configuración como estaba, porque alguien de una sede podría desviar los cobros de todas a otra cuenta.

**Desactivar una cuenta** quita los medios de pago que tiene asociados. Si alguno es de toda la empresa o de una sede sin acceso para la persona, se rechaza con 403: si no, sería otra forma de cambiar lo de los demás.

**Lo que se sigue viendo:** los medios de pago de la empresa se muestran a todos, sin el nombre de la cuenta si es de otra sede. Los pagos de un gasto de la empresa se ven completos, también los que hizo otra sede. El nombre de una cuenta es único en toda la empresa, así que el aviso de nombre repetido puede venir de otra sede; no dice de cuál.

### D6. Avisos

Los avisos leen los vencimientos de todas las sedes a propósito y después se filtran por persona. Se conserva ese método y la ruta usa otro que filtra, como en gastos y alquileres.

## Risks / Trade-offs

- **[Riesgo]** Quien mueve hoy dinero de la cuenta de otra sede recibirá 403. → Es lo que pide el issue; puede usar una cuenta de la empresa.
- **[Riesgo]** Un encargado de una sede que hoy crea gastos de la empresa ya no podrá. → Puede crearlos en su sede o pedirlo a quien tiene todas.
- **[Riesgo]** Los hallazgos se dedujeron del código, no del informe privado. → El dueño los contrasta antes de cerrar.
- Los movimientos de una cuenta de la empresa los ve quien tenga `FINANZAS:VER`, aunque vengan de otra sede. Es la naturaleza de una cuenta compartida y no cambia.

## Migration Plan

Sin migraciones. Para volver atrás basta revertir el commit.

## Open Questions

Ninguna.
