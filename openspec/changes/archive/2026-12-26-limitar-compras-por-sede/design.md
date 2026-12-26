# Design

## Context

Leído en el código del módulo `compras`. "Sin revisar" quiere decir que basta el identificador y el permiso del módulo.

| Servicio | Operación | Hoy |
|---|---|---|
| `ComprasServicio` | detalle, corregir comprobante, anular | sin revisar |
| `ComprasServicio` | repetir una `Idempotency-Key` | devuelve la compra de cualquier sede |
| `AdjuntosServicio` | adjuntar, listar, descargar, quitar | comprueba que el documento exista, no su sede |
| `PedidosServicio` | detalle, mensaje, resumen, trazabilidad | sin revisar |
| `PedidosServicio` | editar, quitar y marcar líneas, cerrar, anular | sin revisar |
| `RecepcionesServicio` | detalle y todas las operaciones por id, gastos y su anulación | sin revisar |
| `CuentasPagarServicio` | consultar y anular abono, repetir una clave | sin revisar |
| `CuentasPagarServicio` | estado de cuenta, deuda que acompaña al abono | suman todas las sedes |
| `ProveedoresServicio` | deuda en la ficha y la lista, historial de costos | suman todas las sedes |
| `SoporteCompras` | pago con origen `CUENTA` | acepta la cuenta de cualquier sede |

Los listados de compras, recepciones, pedidos, documentos, antigüedad y por vencer ya filtran.

## Goals / Non-Goals

**Goals:** aplicar a compras la regla de sede de #9, #14 y #15, con una prueba por caso.

**Non-Goals:** repartir los proveedores por sede; revisar los módulos de los issues #13, #16 y #17.

## Decisions

### D1. La sede se revisa primero

Cada operación por id carga el registro (bloqueado si va a cambiarlo) y revisa su sede antes que el estado y los datos. Leer usa `visible` → 404; escribir usa `resolver` → 403. No se usa `resolverParaEscribir` en registros ya creados: una sede cerrada debe poder terminar o anular lo pendiente, como hoy. La sede de una compra, un pedido, una recepción o un abono no cambia después de crearse.

En las líneas de pedido y los gastos de recepción, la sede es la del pedido o la recepción que los contiene.

### D2. Repetir una clave

Si la compra o el abono guardado con esa clave es de otra sede, responde 403 sin mostrarlo. Si es visible, se devuelve igual que hoy.

### D3. Sumas del proveedor

El proveedor es de toda la empresa y se sigue viendo completo. Su deuda, su estado de cuenta (incluido el saldo inicial) y su historial de costos cuentan solo las sedes de la persona. La comprobación interna de deuda al abonar no cambia: ya trabaja con la sede del abono.

### D4. Cuenta y empleado de un pago

El pago desde una cuenta de dinero revisa la sede de la cuenta justo antes de sacar el dinero, con un método nuevo de `MovimientosCuentas` (`exigirSede`). No se hace antes para bloquear siempre primero al proveedor y después la cuenta. Una compra que paga una parte y deja otra a crédito lo hacía al revés y podía chocar con un abono; ahora sigue el mismo orden. En todos los casos, si se rechaza, se deshace toda la operación. La cuenta sin sede sirve a todos. La comprobación va donde compras pide el egreso, y no dentro de `MovimientosCuentas.egreso`, que también usan otros módulos con sus propias reglas (issue #13). El empleado de un gasto de recepción usa `CargosPersonal.verificarActivoEnSede`, creado en #15. Eso rechaza además a un empleado cesado, que antes se aceptaba.

Anular una compra, un abono o un gasto devuelve el dinero a la misma cuenta de donde salió, aunque sea de otra sede: es la reversión de algo permitido en su momento.

### D5. Comprobante repetido

Dos compras vigentes no pueden tener el mismo comprobante del mismo proveedor en toda la empresa. El mensaje de conflicto se mantiene y no dice en qué sede está la otra compra.

## Risks / Trade-offs

- **[Riesgo]** Quien paga hoy desde la cuenta de otra sede recibirá 403. → Es lo que pide el issue; puede usar una cuenta de la empresa.
- **[Riesgo]** Dos personas verán deudas distintas del mismo proveedor. → Se documenta en el README.
- **[Riesgo]** Los hallazgos se dedujeron del código, no del informe privado. → El dueño los contrasta antes de cerrar.

## Migration Plan

Sin migraciones. Para volver atrás basta revertir el commit.

## Open Questions

Ninguna.
