# Diseño: Índices para las consultas diarias

## Context

PostgreSQL crea índices para las claves primarias y únicas, pero no para las foráneas. En la base de una empresa hay 157 claves foráneas y 67 no tienen un índice que empiece por su columna.

Para saber cuáles importan se corrieron los flujos de compra, venta, cobro, devolución, traslado, planilla y préstamo contra el backend real, con PostgreSQL registrando cada plan y evitando recorrer tablas enteras siempre que hubiera un índice. Lo que aun así se recorrió entero no tiene índice que usar.

Las migraciones de empresa van por `V1_66` y las de control por `V1_28`.

## Goals / Non-Goals

**Goals:** que el tiempo de abrir, anular o devolver una venta, cargar un producto o revertir un movimiento no crezca con el tamaño de la tabla.

**Non-Goals:** cambiar consultas, o poner índice a todas las claves foráneas.

## Decisions

### D1. Los ocho índices

| Módulo | Índice | Consulta que lo pide |
|---|---|---|
| `ventas` | `venta_linea (venta_id)` | Detalle, anulación, devolución y comprobante |
| `ventas` | `venta_pago (venta_id)` | Lo mismo, y el resumen de ventas |
| `ventas` | `venta_devolucion_linea (devolucion_id)` | Devoluciones de una venta |
| `ventas` | `venta (cliente_id, fecha_hora)`, solo filas con cliente | Últimas cinco ventas de un cliente |
| `inventario` | `kardex (movimiento_id)` | Líneas de un movimiento al anular, revertir o recibir |
| `catalogo` | `producto_codigo_barras (producto_id)` | Cada carga de un producto. Fue la más repetida: 90 veces en los flujos |
| `compras` | `compra (recepcion_id)`, solo filas con recepción | Compras de una recepción |
| `auth` (control) | `token_renovacion (usuario_id)`, solo los no revocados | Cerrar las sesiones de una persona |

Los índices parciales dejan fuera las filas que nunca se buscan así, como las ventas sin cliente.

### D2. Lo que se deja sin índice

- **Detalle de un periodo de planilla, cuotas y eventos de un préstamo:** se consultan por su padre, pero una tienda junta pocos cientos al año.
- **Alquileres, campañas, puestos, categorías y ubicaciones:** tablas de decenas de filas.
- **Columnas que solo guardan un origen** (`movimiento.revierte_a`, `traslado.movimiento_envio_id`): ninguna consulta busca por ellas.

Descartado: indexar las 67. Cada índice hace más lento registrar y ocupa disco, y la mayoría no se usaría.

### D3. `CREATE INDEX` normal

Bloquea las escrituras de la tabla mientras se crea. Las migraciones corren al arrancar, antes de que la instancia se dé por disponible. Cuánto tardan se mide al programar (tarea 3.2).

Descartado: `CREATE INDEX CONCURRENTLY`. No bloquea, pero no puede ir dentro de la transacción de la migración y, si falla, deja un índice inválido que hay que borrar a mano.

Cada índice va en su propia migración, así que cada transacción retiene una sola tabla. Juntos, los de ventas podían cruzarse con una venta en curso: la venta escribe primero en `venta` y después en `venta_linea`, y PostgreSQL cancelaba una de las dos. Si era la migración, la empresa quedaba en mantenimiento hasta repetirla. Lo encontró la revisión de seguridad.

### D4. La prueba mira el plan, no el reloj

Una prueba que mide milisegundos falla cuando el equipo está cargado. La prueba pide el plan con `enable_seqscan = off` y comprueba que nombre el índice. Falla si alguien borra el índice o lo cambia por uno que no sirve. No detecta un cambio en la consulta real, porque la prueba usa una copia; capturar la de Hibernate costaría más de lo que aporta.

## Risks / Trade-offs

- [Al actualizar, una empresa con millones de filas tarda en arrancar] → es una sola vez y cada empresa se migra aparte. Hoy no hay ninguna de ese tamaño.
- [Con otra instancia encendida durante la actualización, sus ventas esperan a que termine el índice] → el límite de espera de 10 segundos las rechaza sin registrarlas a medias y se pueden repetir. Conviene actualizar fuera del horario de venta.
- [Otra propuesta puede tomar antes el mismo número de migración] → se numera al programar.

## Migration Plan

Solo agrega índices. Para volver atrás basta con borrarlos; el código anterior funciona con ellos.

## Open Questions

Ninguna.
