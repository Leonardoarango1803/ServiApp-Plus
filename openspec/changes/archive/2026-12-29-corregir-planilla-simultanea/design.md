# Design

## Context

- `PagosPlanillaServicio.anular` lee el pago, bloquea su periodo y vuelve a leer el pago con `findById`. La segunda lectura no va a la base: Hibernate devuelve el objeto que ya tenía en memoria, leído antes de esperar. Quien esperó sigue viendo el pago vigente y lo revierte otra vez. Ninguna restricción de la base lo impide.
- `pagar` guarda en cada pago `clave + ":" + id del periodo` y busca los repetidos por prefijo. Con la clave `abc` encuentra también los de `abc:def`.
- Si encuentra pagos previos, los devuelve sin mirar qué periodos se piden ahora. La columna admite 200 caracteres y no se valida el largo de la clave.
- `generarLote` bloquea a los empleados con `FOR UPDATE`, por apellidos y nombres. En `main` de GitHub, además, vuelve a leer a cada uno ya bloqueado, por si cambió de sede o cesó. `proponer` inserta marcas por fecha y luego por empleado, y cada inserción toma un bloqueo compartido sobre el empleado por la clave foránea. Los dos órdenes no coinciden. Al programar se vio que el bloqueo real es `FOR NO KEY UPDATE` y que, por eso, no chocan (D5).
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

Es repetición si el origen es el mismo y los periodos pagados con esa clave están entre los pedidos. Un periodo pedido que no tiene pago con esa clave se acepta solo si quedó PAGADO con neto 0.00, porque esos no registran pago, aunque después se anulara. En cualquier otro caso responde 409 con el mensaje "La clave de idempotencia ya se usó en otra operación", el mismo que ya usan los demás módulos. Si los periodos pagados son de una sede ajena responde 403 `SEDE_NO_PERMITIDA`, como hasta ahora.

Un pago cuyos netos son todos 0.00 no mueve dinero ni guarda la clave. Guardarla exigiría una migración para un caso sin efecto en el dinero.

La repetición de un pago que después se anuló lo sigue devolviendo, con su estado ANULADO. Para pagar de nuevo se usa otra clave.

### D4. Envíos a la vez con la misma clave

Con clave, `pagar` toma primero `BloqueoTransaccional` sobre `PAGO_PLANILLA:` más la clave, antes de buscar los previos. El segundo envío espera, encuentra el pago y lo devuelve como repetido. Es el primer bloqueo de la operación, así que no se cruza con los demás.

La clave se recorta y admite hasta 100 caracteres, como en `SoporteFinanzas.clave`.

### D5. Pagar bloquea en un solo orden

`pagar` confirma primero todos los borradores, por id de empleado y luego por fecha de inicio, y recién después mueve el dinero, por sede. Así toma todos los cargos antes que la caja o el fondo, y los de varias sedes siempre en el mismo orden. La respuesta conserva el orden pedido.

`generarLote` y `proponer` quedan como estaban. La propuesta aprobada también cambiaba su orden, pero al programar se comprobó que no se cruzan: Hibernate bloquea al empleado con `FOR NO KEY UPDATE`, y ese modo no choca con el bloqueo compartido que toma cada marca nueva. Queda una prueba que lo garantiza.

## Risks / Trade-offs

- [Un cliente que repite una clave para otro pago recibe ahora 409] → antes recibía un pago que no se hizo. Se documenta.
- [Las pruebas simultáneas pueden pasar por casualidad] → cada una fuerza el cruce: otra transacción retiene un registro hasta que las dos operaciones están esperando. Deben fallar con el código actual.

## Migration Plan

Sin migración. Para volver atrás basta el código anterior.
