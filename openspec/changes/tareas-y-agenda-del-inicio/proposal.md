# Proposal

## Why

El inicio diseñado (`PROTOTYPE/diseno/01-inicio-y-menu/DISENO.md`) muestra a cada persona sus tareas de hoy y su agenda de la semana. El backend no tiene ninguna de las dos: lo pendiente está repartido entre los módulos, y la bandeja de avisos solo cubre vencimientos y pide el módulo de notificaciones, que el plan Básico no incluye.

Ya se decidió que las tareas y la agenda se calculan de los otros módulos, sin una lista aparte (issue #31).

## What Changes

- Una consulta nueva da las tareas de hoy. Cada tarea junta lo pendiente de un mismo tipo en una sede: "Recibir traslados, 2".
- Una tarea aparece a quien puede hacerla, según sus permisos, los módulos activos y sus sedes. No depende del nombre del rol, porque cada empresa arma los suyos.
- Una tarea queda hecha cuando se hace el trabajo: la de abrir la caja, al abrirla. Nadie la marca a mano.
- Una consulta nueva da la agenda de una semana: vencimientos, compras por llegar, turnos y comprobantes por enviar.
- Quien puede ver al personal ve los turnos de sus sedes. Los demás ven solo los suyos.
- Al registrar una recepción en camino se puede anotar la fecha en que se espera. Hoy no hay dónde guardarla, y sin ella no se sabe en qué día de la agenda ponerla.
- Las dos consultas funcionan en todos los planes, sin el módulo de notificaciones.
- Si un módulo falla al calcular lo suyo, el resto se entrega igual y la respuesta dice cuál faltó.

Las tareas son estas:

| Tarea | Quién la ve | Pendiente | Hecha hoy |
|---|---|---|---|
| Abrir la caja | `CAJA:OPERAR` | Sede con cajas activas y ninguna abierta hoy | Sede con una caja abierta hoy |
| Cerrar la caja | `CAJA:OPERAR` | Su caja abierta; con `CAJA:SUPERVISAR`, todas | Las cerradas hoy |
| Reponer productos | `INVENTARIO:INGRESAR` o `COMPRAS:ANOTAR` | Productos bajo su mínimo | No se sabe |
| Recibir traslados | `INVENTARIO:RECIBIR` | En tránsito hacia su sede | Recibidos hoy |
| Atender solicitudes de traslado | `INVENTARIO:TRASLADAR` | Pendientes en la sede de origen | Atendidas o rechazadas hoy |
| Enviar la lista de compra | `COMPRAS:ANOTAR` | Lista abierta con productos | Listas enviadas hoy |
| Recibir compras | `COMPRAS:RECIBIR` | En el terminal, o en camino y esperadas hoy o antes | Llegadas a la tienda hoy |
| Contar lo recibido | `COMPRAS:RECIBIR` | Recibidas sin terminar de contar | Conteos terminados hoy |
| Aprobar lo recibido | `COMPRAS:APROBAR` | Por aprobar | Aprobadas hoy |
| Pagar a proveedores | `COMPRAS:PAGAR` | Vencen hoy o ya vencieron | No se sabe |
| Cobrar a clientes | `VENTAS:COBRAR` | Vencen hoy o ya vencieron | No se sabe |
| Pagar gastos, alquileres y préstamos | `FINANZAS:OPERAR` | Vencen hoy o ya vencieron | No se sabe |
| Marcar la asistencia | `PERSONAL:ASISTENCIA` | Con turno ya empezado y sin marca hoy | Marcados hoy |
| Armar los turnos | `PERSONAL:HORARIOS` | Desde el jueves, quienes tienen turnos esta semana y ninguno la próxima | No se sabe |
| Atender pedidos web | `TIENDA_WEB:PEDIDOS` | Los que ya avisa la bandeja | No se sabe |
| Responder mensajes | `MESA_AYUDA:ATENDER` | Conversaciones abiertas, suyas o sin asignar, que esperan respuesta | No se sabe |
| Resolver comprobantes | `FACTURACION:EMITIR` | Los que ya avisa la bandeja | No se sabe |

"No se sabe" quiere decir que la tarea desaparece al terminarla, en vez de quedar como hecha.

Fuera de alcance:
- guardar qué tarjetas y accesos ve cada uno, que va en `inicio-por-rol-y-persona`;
- las demás tarjetas del inicio, como el resumen de ventas o "Esperan tu visto bueno";
- tareas escritas a mano o asignadas a otra persona;
- avisar por la bandeja, correo o WhatsApp de estas tareas;
- los productos sin precio, que dependen de `crear-productos-sin-precio`, todavía sin programar;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

- `plataforma/tareas-agenda`: tareas de hoy y agenda de la semana, calculadas de los módulos según permisos y sedes.

### Modified Capabilities

- `tienda/recepcion-mercaderia`: fecha esperada de llegada, opcional.

## Impact

- `compartido`: dos interfaces nuevas, `FuenteTareas` y `FuenteAgenda`, con el patrón de `FuenteVencimientos`.
- `plataforma`: un paquete `inicio` con dos rutas: `GET /api/v1/inicio/tareas` y `GET /api/v1/inicio/agenda`.
- Una fuente de tareas en `caja`, `inventario`, `compras`, `ventas`, `finanzas`, `personal`, `tiendaweb`, `mesaayuda` y `facturacion`. Una fuente de agenda en `compras`, `personal` y `facturacion`.
- Una migración de empresa: columna opcional `llegada_esperada` en `recepcion`.
- Sin permisos ni dependencias nuevas. La bandeja de avisos no cambia.
- Conviene programarlo sobre `limitar-personal-por-sede` y `limitar-caja-e-inventario-por-sede`, que ya están en `main` de GitHub, y después de `filtrar-compras-por-sede` y `filtrar-finanzas-por-sede`, que hoy tocan esos módulos.
- Documentación: `backend/README.md` y `DISENO.md` de `01-inicio-y-menu` y `06-compras`.
