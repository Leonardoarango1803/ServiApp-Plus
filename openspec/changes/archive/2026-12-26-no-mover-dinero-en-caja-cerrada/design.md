# Design

## Context

- `RegistroCajaServicio.resolver` encuentra la sesión abierta y la carga en memoria sin bloquearla.
- Después se bloquea con `sesiones.bloquear(id)`. Hibernate espera la fila, pero devuelve el objeto que ya tenía. `CajaSesion` no tiene versión, así que tampoco detecta el cambio.
- La comprobación que sigue, `abierta()`, mira ese objeto viejo y nunca rechaza.

| Camino | Quién lo usa |
|---|---|
| `RegistroCajaServicio.registrar` | Ventas, entregas de pedidos web, anulaciones, devoluciones y cobros |
| `OperacionesCompraCajaServicio.sesion` | Compras y pagos a proveedores |
| `OperacionesDineroCajaServicio.sesion` | Préstamos, gastos fijos, alquileres y retiros de una cuenta |
| `PagosPersonalCajaServicio.sesion` | Planilla |

Los tres últimos pasan por `SesionesServicio.bloquearAbierta`. Los movimientos manuales, la separación y el cierre también lo usan, pero antes solo consultan la sede, sin cargar la sesión, y por eso funcionan bien.

## Goals / Non-Goals

**Goals:** que una sesión cerrada nunca reciba movimientos y que el arqueo cuente todo lo que entró antes del cierre.

**Non-Goals:** cambiar cómo se elige la sesión, los códigos de error o el orden de bloqueos.

## Decisions

### D1. Recargar la sesión después de bloquearla

`bloquearAbierta` y `registrar` recargan la sesión con `em.refresh` una vez bloqueada, y recién entonces miran si sigue abierta. Son los dos únicos lugares por los que pasa todo movimiento, así que una operación nueva queda cubierta.

Es seguro porque la sesión solo se modifica al abrirla y al cerrarla, y el cierre la recarga antes de cambiarla.

Descartado: que `resolver` devuelva solo el id. También sirve, pero obliga a reescribir sus consultas, y cualquier otra lectura previa volvería a traer el error, como la que hace hoy `revertirCaja`.

Descartado: agregar una versión a la sesión. Necesita una migración y no evita la espera.

### D2. Se rechaza, no se cambia de caja

La operación que llegó tarde responde 409, con el mensaje que ya tiene cada camino: `CONFLICTO` en ventas, entregas de pedidos web, anulaciones, devoluciones y cobros; `SESION_CERRADA` en los demás.

Descartado: buscar otra sesión abierta y seguir. La persona creería que el dinero entró a una caja y estaría en otra, o en ninguna.

## Risks / Trade-offs

- [Quien vende recibe un error si la caja se cierra en ese instante] → la venta no queda registrada y basta con repetirla. Es preferible a un arqueo mal cerrado.
- [Una consulta más por operación de caja] → es una lectura por id de una fila ya bloqueada.
- [Las pruebas simultáneas pueden pasar por casualidad] → cada una fuerza el cruce con `aLaVez`: retiene la sesión hasta que las dos operaciones esperan.

## Migration Plan

Sin migración. Para volver atrás basta el código anterior.

## Open Questions

Ninguna.
