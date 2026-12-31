# Proposal

## Why

Al devolver un pago en línea, el sistema llama a la pasarela y recién después lo anota (issue #61). Eso permite dos errores con dinero:

- **La pasarela devuelve el dinero pero responde tarde.** A los 10 segundos el sistema contesta que la pasarela no está disponible y no guarda nada. Quien lo intenta otra vez pide la devolución de nuevo.
- **Dos personas devuelven el mismo pago a la vez.** Las dos solicitudes pueden llegar a la pasarela, porque el cobro se bloquea después de la llamada.

Pasa igual al cancelar un pedido pagado, que también devuelve el dinero. Se vio leyendo el código; la primera tarea es reproducirlo con pruebas.

## What Changes

- La devolución se **anota antes** de llamar a la pasarela, como `PENDIENTE`, y se cierra con la respuesta.
- Un cobro tiene **una sola devolución pendiente** a la vez. Otra responde 409 `REEMBOLSO_PENDIENTE`, sin llamar a la pasarela.
- Si la pasarela no responde, la devolución queda pendiente. El sistema le pregunta cada minuto qué pasó y la cierra solo.
- Si la pasarela no permite preguntar, o sigue sin responder, aparece en los avisos. Una persona con permiso para reembolsar la cierra a mano: «sí se devolvió», con el número de operación, o «no se devolvió», con el motivo.
- Cada devolución lleva una clave propia, para que la pasarela que lo admita no la repita.
- Un pedido con una devolución pendiente no se entrega ni se cancela hasta que se resuelva.
- Cancelar un pedido pagado que ya se marcó **listo** también devuelve el dinero. Hoy el pedido se cancela y el dinero no vuelve al cliente. Se agregó durante la programación, con aprobación del dueño.

Fuera de alcance:
- cerrar un cobro que quedó en revisión por un monto distinto: es otro problema y necesita su propuesta;
- las notificaciones de pago y los mensajes que no se guardan por falta de conexión (#62);
- las devoluciones en efectivo de una venta, que no pasan por la pasarela;
- las pantallas.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/pagos-en-linea`: devoluciones pendientes, una a la vez, y cómo se resuelven.
- `tienda/pedidos-web`: pedido con una devolución pendiente.

## Impact

- `pagos`: `ReembolsosServicio`, la interfaz `PasarelaPago`, la pasarela simulada, el proceso de cada minuto, la conciliación y los avisos.
- `tiendaweb`: cancelar y entregar un pedido. `compartido`: contrato `CobrosEnLinea`.
- Una migración por empresa: estado `PENDIENTE`, un índice y quién cerró la devolución. No cambia datos existentes.
- **Cambia una respuesta:** cuando la pasarela no contesta una devolución, sale 409 `REEMBOLSO_PENDIENTE` en vez de 503 `PASARELA_NO_DISPONIBLE`.
- Una ruta nueva, con el permiso que ya existe. Sin dependencias nuevas.
