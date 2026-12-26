# Design

## Context

- `PagosPlanillaServicio.anular` lee el pago, bloquea su periodo y vuelve a leer el pago con `findById`. La segunda lectura no va a la base: Hibernate devuelve el objeto que ya tenía en memoria, leído antes de esperar. Quien esperó sigue viendo el pago vigente y lo revierte otra vez. Ninguna restricción de la base lo impide.
- `pagar` guarda en cada pago `clave + ":" + id del periodo` y busca los repetidos por prefijo. Con la clave `abc` encuentra también los de `abc:def`.
- Si encuentra pagos previos, los devuelve sin mirar qué periodos se piden ahora. La columna admite 200 caracteres y no se valida el largo de la clave.
- `generarLote` bloquea a los empleados con `FOR UPDATE`, por apellidos y nombres. En `main` de GitHub, además, vuelve a leer a cada uno ya bloqueado, por si cambió de sede o cesó. `proponer` inserta marcas por fecha y luego por empleado, y cada inserción toma un bloqueo compartido sobre el empleado por la clave foránea. Los dos órdenes no coinciden.
- `pagar` bloquea los periodos ordenados, pero los confirma y paga en el orden pedido. Al confirmar bloquea los cargos de cada empleado, y al pagar, la sesión de caja o el fondo.
- `UUID.compareTo` de Java no ordena igual que PostgreSQL. El orden del texto del UUID sí coincide con el de la base.

## Goals / Non-Goals

**Goals:** que el dinero vuelva una sola vez, que un pago nunca se dé por hecho sin estarlo y que las operaciones simultáneas terminen.

**Non-Goals:** cambiar las reglas de cálculo, ni el modo de bloqueo del resto del sistema.

## Decisions

### D1. Anular lee el pago después de bloquear

`anular` obtiene solo el id del periodo con una consulta que no carga el pago, bloquea el periodo y después lee el pago por primera vez. Con el aislamiento actual de la base, esa lectura ya ve la anulación de la otra persona y responde 409.

La sede se sigue revisando al bloquear el periodo, antes de cualquier efecto.

Descartado: `em.refresh(pago)`, que usan compras y ventas. También sirve, pero deja en memoria un dato viejo entre las dos lecturas, que es lo que causó el error.

### D2. Comparación exacta de la clave

Se mantiene el formato guardado. Tras buscar por prefijo, solo cuenta el pago cuya clave guardada sea igual a la clave recibida, más `:` y el id de su propio periodo. Como el id se conoce, la comparación no es ambigua aunque la clave tenga `:`. Los pagos ya guardados siguen valiendo y no hace falta migrar.

Descartado: rechazar las claves con `:`. Rompería a clientes que ya las usan y dejaría igual los pagos guardados.

### D3. Misma clave con otro contenido

Es repetición si el origen es el mismo y los periodos pagados con esa clave están entre los pedidos. Un periodo pedido que no tiene pago con esa clave se acepta solo si quedó PAGADO con neto 0.00, porque esos no registran pago. En cualquier otro caso responde 409 con el mensaje "La clave de idempotencia ya se usó en otra operación", el mismo que ya usan los demás módulos y el caso de otra sede.

La repetición de un pago que después se anuló lo sigue devolviendo, con su estado ANULADO. Para pagar de nuevo se usa otra clave.

### D4. Envíos a la vez con la misma clave

Con clave, `pagar` toma primero `BloqueoTransaccional` sobre `PAGO_PLANILLA:` más la clave, antes de buscar los previos. El segundo envío espera, encuentra el pago y lo devuelve como repetido. Es el primer bloqueo de la operación, así que no se cruza con los demás.

La clave se recorta y admite hasta 100 caracteres, como en `SoporteFinanzas.clave`.

### D5. Un solo orden: el id del empleado

- `generarLote` bloquea de una vez a los empleados activos de la sede, ordenados por id en la base, y los lee ya bloqueados. La consulta filtra por sede y estado al bloquear, así que conserva la comprobación de quien se mudó o cesó. Después genera, y la respuesta sale por apellidos, nombres e id.
- `proponer` guarda las marcas por id de empleado, comparado como texto, y luego por fecha. La respuesta conserva el orden actual, por fecha.
- `pagar` confirma primero todos los borradores, por id de empleado y luego de periodo, y recién después mueve el dinero en el orden pedido. Así toma todos los cargos antes que la caja o el fondo.

El id no se repite, así que resuelve también el caso de dos empleados con el mismo nombre.

Descartado: ordenar por nombre con el id como desempate. El nombre se puede editar entre las dos operaciones.

Descartado: un bloqueo por sede. Haría esperar a operaciones que no se tocan, como marcar a una persona.

## Hallazgos de la implementación

- **Planilla y propuesta de asistencia no se cruzan.** Hibernate bloquea al empleado con `FOR NO KEY UPDATE`, no con `FOR UPDATE`, y la clave foránea de cada marca nueva toma `FOR KEY SHARE`: los dos modos son compatibles en PostgreSQL. La prueba retiene a un empleado con `FOR KEY SHARE` y la planilla no espera, ni con el código anterior. Por eso `generarLote` y `proponer` quedan como estaban: cambiarlos no corrige nada y haría que la planilla bloquee a todos los empleados desde el inicio. La prueba queda como regresión de que las dos terminan.
- **Los dos pagos cruzados sí chocaban:** confirmar un periodo bloquea los cargos pendientes de su empleado, y con el código anterior la base cancelaba uno de los dos pagos con un 500. Se corrige con D5 en `pagar`.
- `pagar` ordena por el texto del UUID (`ORDEN_BASE`) también los periodos que bloquea, para usar el mismo orden que la base.
- Una repetición con la clave también revisa la sede de cada periodo pedido de más, antes de comparar el contenido.
- Revisión de seguridad: el dinero se mueve ordenado por sede, porque la caja y el fondo se bloquean por sede; dos pagos de varias sedes pedidos en orden contrario podían cancelarse. La respuesta conserva el orden pedido.
- Revisión de seguridad: una repetición busca también la clave sin recortar, como se guardaba antes de este cambio.

## Risks / Trade-offs

- [Un cliente que repite una clave para otro pago recibe ahora 409] → antes recibía un pago que no se hizo. Se documenta.
- [Las pruebas simultáneas pueden pasar por casualidad] → cada una fuerza el cruce: otra transacción retiene un registro hasta que las dos operaciones están esperando. Deben fallar con el código actual.

## Migration Plan

Sin migración. Para volver atrás basta el código anterior.
