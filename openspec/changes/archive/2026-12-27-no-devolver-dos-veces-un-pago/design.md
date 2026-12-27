# Design

## Context

`ReembolsosServicio.reembolsar` lee el cobro sin bloquearlo, llama a la pasarela dentro de la transacción y después bloquea, valida otra vez y guarda. `GestionPedidosServicio.cancelar` lo llama con el pedido bloqueado. Durante la llamada, de hasta 10 segundos, se ocupa una de las 5 conexiones de la empresa.

## Goals / Non-Goals

**Goals:** que nunca se pida dos veces la misma devolución y que toda devolución pedida quede anotada, aunque se apague el servidor.

**Non-Goals:** reintentar devoluciones de forma automática. El sistema pregunta, pero no vuelve a pedir.

## Decisions

### D1. Tres pasos, sin transacción durante la llamada

1. **Anotar.** Bloquea el cobro, valida el monto, comprueba que no haya otra pendiente, guarda la devolución `PENDIENTE` y confirma.
2. **Pedir.** Llama a la pasarela sin ocupar una conexión.
3. **Cerrar.** Bloquea el cobro y la devolución, sin límite de espera. Si sigue `PENDIENTE`, la pasa a `EXITOSO` y ajusta el cobro, o a `RECHAZADO`.

Un índice único parcial sobre el cobro, para las filas `PENDIENTE`, respalda la regla en la base. Una devolución manual no llama a nadie: se guarda en una sola transacción, y también se rechaza si hay otra pendiente.

Descartado: mantener el cobro bloqueado durante la llamada. Evita la doble solicitud simultánea, pero no la respuesta tardía, y ocupa una conexión.

### D2. Qué significa no tener respuesta

Cualquier fallo de comunicación deja la devolución `PENDIENTE`, aunque parezca que no llegó. Solo una respuesta de la pasarela la cierra como rechazada. Quien la pidió recibe 409 `REEMBOLSO_PENDIENTE` con su identificador y un mensaje que pide no repetirla.

Si el servidor se apaga entre los pasos 1 y 3, queda igual y se resuelve por el mismo camino.

### D3. Preguntar a la pasarela

`PasarelaPago.reembolsar` recibe la clave de la devolución, que es su identificador. Se agrega `consultarReembolso`, que responde devuelto, rechazado, no existe o no se puede consultar.

El proceso de cada minuto revisa las pendientes de más de un minuto. «No existe» solo la cierra como rechazada si pasaron 10 minutos desde que se pidió, porque la solicitud todavía podría estar en camino. Las consultas llevan el límite de espera normal: se repiten sin pérdida.

### D4. Cierre a mano

`POST /api/v1/cobros-en-linea/{cobroId}/reembolsos/{reembolsoId}/resolucion {devuelto, referencia?, motivo?}` exige `PAGOS_EN_LINEA:REEMBOLSAR`. Se permite después de 10 minutos y pide la referencia si se devolvió, o el motivo si no. Guarda quién la cerró y queda en el historial del cobro.

A los 10 minutos la devolución aparece en los avisos, en la misma fuente que los cobros en revisión.

Riesgo: alguien puede marcar «no se devolvió» por error y pedirla otra vez. Por eso pide el motivo, queda su nombre y, si la pasarela permite preguntar y dice que sí se devolvió, vale lo que dice la pasarela. Si permite preguntar pero está caída, no se acepta «no se devolvió» hasta que responda.

### D5. Pedidos web

Cancelar un pedido pagado sigue los mismos tres pasos. El primero bloquea el pedido y anota la devolución juntos; el tercero cierra la devolución y cancela el pedido juntos.

Si queda pendiente, el pedido no cambia de estado. Mientras tanto, entregarlo, cancelarlo o renovar su reserva responde 409 `REEMBOLSO_PENDIENTE`. Cuando la pasarela confirma, la persona vuelve a cancelar: ya no queda nada por devolver y no se llama a la pasarela.

Descartado: cancelar solo cuando llegue la respuesta. Obliga a guardar la intención y a actuar sobre un pedido que alguien pudo dejar de mirar.

### D6. Orden de bloqueos

Pedido, cobro, cuenta de la pasarela, devolución. Cancelar un pedido sin pagar no toca el cobro, porque una notificación los toma al revés. El cierre automático no toca el pedido.

## Risks / Trade-offs

- [Una pasarela que no permite preguntar] → todo lo que no responda se cierra a mano. La guía para conectar una pasarela pedirá la consulta y la clave.
- [Una devolución pendiente retiene el pedido] → es preferible a entregarlo con el dinero devuelto. Se puede cerrar a mano a los 10 minutos.
- [La cuenta se elimina o cambia de credenciales con algo pendiente] → se impide. Con las de otro comercio, la pasarela diría que la devolución no existe.
- [Quien use hoy el 503 de una devolución] → no hay pantallas conectadas todavía.

## Migration Plan

La migración amplía los valores permitidos de `resultado`, agrega el índice y dos columnas opcionales. Las devoluciones existentes quedan igual. Para volver atrás, antes hay que cerrar las pendientes.

## Open Questions

Ninguna.
