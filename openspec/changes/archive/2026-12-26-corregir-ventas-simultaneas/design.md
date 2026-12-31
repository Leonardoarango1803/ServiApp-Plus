# Design

## Context

- `Cliente`, `Cargo` y `ReporteDiario` no tienen versión, y Hibernate reescribe todas sus columnas al guardar. Un objeto leído antes de tiempo pisa lo que otro cambió.
- `ClientesServicio.actualizar` lee al cliente sin bloqueo. Cobros y ventas a cuenta sí lo bloquean.
- `VentasServicio.anular` resta la deuda sin bloqueo cuando la venta a cuenta no tiene documento por cobrar. Ese caso ya no existe: la migración `V1_11` creó el documento de las ventas anteriores y desde entonces toda venta a cuenta genera el suyo.
- `CargosServicio.anularCargo` lee el cargo sin bloqueo. `PlanillaServicio.confirmar` sí lo bloquea, con `pendientesBloqueados`.
- `PlanillaServicio.anular` devuelve lo descontado a los cargos sin bloquearlos. Un cargo puede estar descontado en parte en un periodo y seguir pendiente en otro.
- `ReportesDiariosServicio` busca el reporte por sede y fecha, le suma y lo guarda, sin bloqueo, en `aportarConsumo` y `aportarCierre`. `corregir` conserva los consumos que leyó. Si el reporte no existe, dos altas a la vez chocan con la restricción única.
- Orden de bloqueos actual:

| Operación | Orden |
|---|---|
| Venta | cliente → caja → cuentas → productos |
| Entrega de un pedido web | caja → cuentas → productos |
| Devolución | productos → cliente → caja |
| Anulación | cargo → cliente → productos → caja → cuentas |

## Goals / Non-Goals

**Goals:** que ninguna de estas operaciones borre lo que hizo otra, y que las simultáneas terminen.

**Non-Goals:** agregar versiones a las tablas, cambiar reglas de cálculo o el modo de bloqueo del resto del sistema. Corregir un reporte sigue reemplazando los montos declarados por los que escribe la persona.

## Decisions

### D1. Bloquear en la primera lectura

- `ClientesServicio.actualizar` carga al cliente con `clientes.bloquear(id)`, que ya existe.
- `anularCargo` carga el cargo con un `bloquear(id)` nuevo en su repositorio, antes de mirar su estado y sus descuentos.

Así la primera lectura ya trae lo que confirmó la otra operación, y no queda en memoria un dato viejo.

Descartado: agregar `@Version`. Exige una migración y convierte la espera en un error que la persona tendría que resolver.

Descartado: guardar solo las columnas cambiadas (`@DynamicUpdate`). Arregla la edición del cliente, pero no los casos que suman o restan.

### D2. Quitar la resta sin documento

Se elimina de `VentasServicio.anular` la rama que resta la deuda de una venta sin documento. El saldo del cliente es la suma de sus documentos, así que restar algo que no está en ellos lo descuadra.

Descartado: conservarla con bloqueo. Mantendría un camino sin uso y contrario al spec.

### D3. Anular un periodo bloquea los cargos del empleado

Al anular un periodo ya confirmado se bloquean primero todos los cargos del empleado, por fecha y creación, el mismo orden de `pendientesBloqueados`. Después se restituye y se revierte la condonación, si la hubo.

### D4. El reporte del día se bloquea por sede y fecha

`registrar`, `corregir`, `aportarCierre` y `aportarConsumo` toman `BloqueoTransaccional` sobre `REPORTE_DIARIO:` más la sede y la fecha, antes de leer el reporte. Cubre también el alta, porque no hace falta que la fila exista.

`corregir` recibe solo el id: obtiene la sede y la fecha con una consulta que no carga el reporte, revisa la sede, bloquea y recién después lo lee.

Descartado: bloquear la fila. No protege la primera alta del día.

### D5. Un solo orden: cargo, cliente, caja, cuentas y productos

- La venta y la entrega del pedido web quedan como están.
- `anular` mueve la caja y las cuentas antes de devolver el stock.
- `devolver` reduce la deuda y registra el reembolso en la caja antes de devolver el stock.

Todo sigue en la misma transacción: si algo falla, no queda nada hecho. Solo puede cambiar qué error se ve primero cuando hay dos a la vez.

Descartado: poner los productos primero. Obligaría a cambiar también la venta y la entrega, que son las más usadas, y retendría los productos más tiempo.

## Risks / Trade-offs

- [Los aportes al reporte de una sede y un día se atienden de uno en uno] → duran poco, y las otras sedes y fechas no esperan.
- [Editar un cliente espera si se le está cobrando] → es la espera que evita el error.
- [Una operación nueva podría usar otro orden] → el orden queda escrito en `backend/README.md`.
- [Las pruebas simultáneas pueden pasar por casualidad] → cada una fuerza el cruce reteniendo un registro hasta ver esperar a la operación. Deben fallar con el código actual.

## Migration Plan

Sin migración. Para volver atrás basta el código anterior. `CuentasCobrarServicio.recalcular` ya sirve para rehacer el saldo de los clientes desde sus documentos, si hiciera falta.

## Open Questions

Ninguna.
