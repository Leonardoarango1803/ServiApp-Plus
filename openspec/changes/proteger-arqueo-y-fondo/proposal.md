# Proposal

## Why

El arqueo sirve si quien cuenta no sabe cuánto debería haber. Hoy el cajero lo ve durante todo el turno: la consulta de su sesión trae el efectivo esperado. También puede averiguarlo al cerrar. Si declara un monto que no cuadra, el servidor rechaza el cierre con el faltante exacto y no guarda ese intento.

En el fondo de guardado pasa algo parecido: cualquiera que opere una caja puede registrar un depósito, un paso de dinero o un retiro del dueño.

El dueño decidió el 25 de diciembre de 2026 que el cajero no ve el monto hasta contar, y que del fondo saca solo para mercadería y gastos. Issue #25.

## What Changes

- Con la sesión abierta, quien no tiene `CAJA:SUPERVISAR` no recibe el efectivo esperado ni el total vendido en efectivo. Tampoco lo dicen los mensajes de error.
- Contar pasa a ser un paso propio, antes de cerrar. Cada conteo queda guardado con lo que debía haber en ese momento, y al responder se ve la diferencia. Quien supervisa ve todos los conteos de la sesión.
- **BREAKING**: sin `CAJA:SUPERVISAR`, cerrar exige un conteo vigente con el mismo monto. Si no lo hay, responde 422 `CONTEO_REQUERIDO`.
- **BREAKING**: del fondo, con `CAJA:OPERAR` se saca solo para gastos y mercadería. Las demás salidas piden también `CAJA:SUPERVISAR`.
- **BREAKING**: el retiro del dueño pide `CAJA:SUPERVISAR` también cuando sale de la caja. Si no, bastaría con sacarlo de ahí.
- **BREAKING**: pasar dinero entre apartados pide `CAJA:CONFIGURAR`, como crearlos y cerrarlos.
- Pasar dinero del fondo a la caja es una sola operación, con `CAJA:SUPERVISAR`. Hoy son dos registros sueltos.

En una sede que registra solo el total del día no cambia el cierre ni lo que se ve. Ahí las ventas se calculan a partir del conteo, así que no hay un monto esperado contra el cual comparar.

Fuera de alcance:
- ocultar los movimientos: el cajero sigue viendo cada venta y cada movimiento, y sumándolos podría calcular el monto;
- lo que otros permisos muestran, como `FINANZAS:VER`, que incluye el efectivo en cajas, o `VENTAS:REPORTE`;
- agregar los conteos a los reportes personalizados;
- los depósitos y los demás egresos que salen de la caja, que siguen como hoy;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/caja`: quién ve el efectivo esperado, conteos guardados, conteo exigido para cerrar, retiro del dueño y paso del fondo a la caja.
- `tienda/fondo-guardado`: qué salidas y traspasos puede registrar cada permiso.

## Impact

- Módulo `caja`: `SesionesServicio`, `FondoServicio` y sus dos controladores. Dos rutas nuevas: `POST /api/v1/cajas/sesiones/{id}/conteos` y `POST /api/v1/fondo-guardado/pases-a-caja`.
- Una migración en la base de cada empresa: la tabla `caja_conteo`. Sin permisos ni dependencias nuevas.
- `EFECTIVO_INSUFICIENTE` llega sin el monto a quien no supervisa, también al pagar compras, planilla, préstamos o alquileres desde la caja.
- Los roles que cada empresa haya creado para sus cajeros pierden las operaciones reservadas. El rol Administrador no cambia.
- Documentación: `backend/README.md` y `PROTOTYPE/diseno/04-ventas-y-caja`, donde el cajero todavía puede pasar dinero entre apartados.
