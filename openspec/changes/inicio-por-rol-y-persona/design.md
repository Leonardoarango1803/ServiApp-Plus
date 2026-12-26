# Design

## Context

- `usuario_rol` tiene solo `usuario_id` y `rol_id`. `RolesApi.asignarRoles` borra todas las filas de la persona y las vuelve a insertar.
- Los controladores reciben los roles como `Set<UUID>`, que no asegura conservar el orden enviado.
- El sistema crea solo el rol Administrador (`sistema = true`). Los demás los arma cada empresa, con el nombre y los permisos que quiera.
- `PROTOTYPE/diseno/01-inicio-y-menu` guarda el inicio en el navegador: una lista de accesos y una de tarjetas con su ancho, en doce columnas.
- `proteger-usuarios-y-roles` agrega el borrado de roles que nadie usa y las reglas sobre quién asigna cada rol.

## Goals / Non-Goals

**Goals:** guardar las tres capas, saber el rol principal y no mostrar nada que la persona no pueda usar.

**Non-Goals:** decidir permisos desde el inicio, ni dar datos de las tarjetas.

## Decisions

### D1. Columna orden en usuario_rol

`orden INT NOT NULL`, único por persona. `asignarRoles` lee los actuales antes de borrar, conserva su orden relativo, agrega los nuevos en el orden enviado y numera desde 1. Los controladores pasan a `LinkedHashSet<UUID>`.

Enviar los mismos roles en otro orden no cambia el principal. Así, guardar la ficha de una persona no le cambia el inicio por accidente.

Descartado: una fecha de asignación. Dos roles dados a la vez empatan.

### D2. Orden de quienes ya tienen varios roles

La migración numera con el rol de sistema primero, luego por `creado_en` del rol (los que no tienen, al final) y por nombre. Es una suposición: el dato real no existe. Cada persona puede personalizar su inicio si no le sirve.

Descartado: dejar que quien administra lo decida para cada persona antes de usar el inicio. Frena a todos por un detalle que afecta a pocos.

### D3. Dos tablas con el inicio completo

`inicio_rol(rol_id PK, REFERENCES rol ON DELETE CASCADE, contenido JSONB)` e `inicio_usuario(usuario_id PK, contenido JSONB)`, con quién y cuándo lo cambió. El contenido lleva `accesos` (códigos en orden) y `tarjetas` (código y ancho, en orden). Se guarda entero: no hay cambios parciales que combinar entre capas.

Descartado: guardar solo las diferencias con la capa anterior. Un cambio en el rol movería el inicio de quien ya lo personalizó, y se decidió lo contrario.

### D4. Cómo se resuelve

El inicio de una persona es el suyo si existe; si no, el de su rol principal; si no, el original. Después se quitan las tarjetas y accesos sin módulo activo o sin permiso. La respuesta dice de dónde salió: `PERSONA`, `ROL` u `ORIGINAL`.

Lo quitado no se borra: si el módulo vuelve, reaparece. Al guardar de nuevo se reemplaza todo, y lo que no se veía se pierde.

### D5. Catálogo en código

Un enumerado con código, módulo, permisos (basta uno), y ancho inicial y mínimo. La pantalla conoce el dibujo de cada tarjeta, así que una nueva siempre llega con una versión nueva.

| Tarjeta | Módulo | Permisos | Inicial | Mínimo |
|---|---|---|---|---|
| `RESUMEN` | ninguno | ninguno | 3 | 3 |
| `TAREAS` | ninguno | ninguno | 5 | 4 |
| `AGENDA` | ninguno | ninguno | 4 | 3 |
| `VENTAS_SEMANA` | REPORTES | `VENTAS:REPORTE` | 6 | 4 |
| `MEDIOS_PAGO` | REPORTES | `VENTAS:REPORTE` | 4 | 3 |
| `POR_COBRAR` | VENTAS | `VENTAS:CUENTAS`, `VENTAS:COBRAR` | 4 | 3 |
| `POR_REPONER` | INVENTARIO | `INVENTARIO:VER` | 4 | 3 |
| `SEDES` | VENTAS | `VENTAS:REPORTE` | 6 | 4 |
| `VISTO_BUENO` | ninguno | `COMPRAS:APROBAR`, `PLANILLA:PAGAR` | 6 | 4 |
| `MI_CAJA` | CAJA | `CAJA:OPERAR` | 4 | 3 |
| `TE_ESPERAN` | ninguno | `MESA_AYUDA:ATENDER`, `TIENDA_WEB:PEDIDOS` | 4 | 3 |
| `LLEGA_Y_SALE` | ninguno | `COMPRAS:RECIBIR`, `INVENTARIO:TRASLADAR`, `INVENTARIO:RECIBIR` | 7 | 4 |
| `EQUIPO_HOY` | PERSONAL | `PERSONAL:VER` | 5 | 4 |
| `PERSONAL_PENDIENTE` | PERSONAL | `PERSONAL:ASISTENCIA`, `PERSONAL:HORARIOS` | 5 | 4 |
| `COMPROBANTES` | FACTURACION | `FACTURACION:EMITIR`, `FACTURACION:CONSULTAR` | 7 | 4 |
| `REGISTRO_MES` | FACTURACION | `FACTURACION:CONSULTAR` | 5 | 3 |
| `PEDIDOS_WEB` | TIENDA_WEB | `TIENDA_WEB:PEDIDOS` | 4 | 3 |

En las tarjetas que juntan varios módulos, un permiso cuenta solo si su módulo está activo.

| Acceso | Módulo | Permisos |
|---|---|---|
| `NUEVA_VENTA` | VENTAS | `VENTAS:CREAR` |
| `REGISTRAR_COBRO` | VENTAS | `VENTAS:COBRAR` |
| `CERRAR_CAJA` | CAJA | `CAJA:OPERAR` |
| `RECIBIR_PEDIDO` | COMPRAS | `COMPRAS:RECIBIR` |
| `NUEVO_TRASLADO` | INVENTARIO | `INVENTARIO:TRASLADAR` |
| `AGREGAR_PRODUCTO` | INVENTARIO | `INVENTARIO:EDITAR` |
| `CAMBIAR_PRECIO` | PRECIOS | `PRECIOS:CAMBIAR` |
| `RESPONDER_MENSAJES` | MESA_AYUDA | `MESA_AYUDA:ATENDER` |
| `REGISTRAR_GASTO` | FINANZAS | `FINANZAS:OPERAR` |
| `MARCAR_ASISTENCIA` | PERSONAL | `PERSONAL:ASISTENCIA` |
| `VER_TURNOS` | PERSONAL | `PERSONAL:VER` |
| `INVITAR_PERSONA` | CONFIGURACION | `CONFIGURACION:USUARIOS` |
| `EMITIR_COMPROBANTE` | FACTURACION | `FACTURACION:EMITIR` |
| `VER_COMPROBANTES` | FACTURACION | `FACTURACION:CONSULTAR` |
| `REGISTRO_VENTAS` | FACTURACION | `FACTURACION:CONSULTAR` |
| `VER_REPORTES` | REPORTES | `REPORTES:VER` |

Descartado: una tabla en la base de control. Permitiría cambiar el catálogo sin publicar, pero la pantalla no sabría dibujar lo nuevo.

### D6. Originales

- **Administrador:** `RESUMEN` 3, `TAREAS` 5, `AGENDA` 4, `SEDES` 6 y `VISTO_BUENO` 6, con `NUEVA_VENTA`, `RECIBIR_PEDIDO` y `REGISTRAR_GASTO`.
- **Los demás:** `RESUMEN` 3, `TAREAS` 5 y `AGENDA` 4, con los tres primeros accesos del catálogo que permitan sus roles.

El sistema no adivina un inicio por el nombre del rol: "Cajero" puede llamarse de cualquier modo. Los inicios del prototipo para cajero, almacenero y los demás quedan como ejemplos de lo que la empresa puede armar.

### D7. Validación al guardar

- Hasta seis accesos y al menos una tarjeta, sin códigos repetidos.
- Ancho entre el mínimo de la tarjeta y 12.
- Un código que no existe, o que la persona o el rol no pueden usar, da 400 indicando el campo y el código.

El inicio de un rol se valida con los permisos de ese rol, no con los de quien lo edita. El cuerpo tiene un tamaño fijo por estas reglas, así que nadie puede usarlo para guardar otra cosa.

### D8. Permisos y auditoría

El inicio propio pide solo una sesión con empresa. El de un rol pide `CONFIGURACION:ROLES` y también se puede cambiar en el rol Administrador, que no admite otros cambios. El de rol se audita; el personal no, porque es una preferencia.

Un acceso de soporte recibe el original según sus permisos. No tiene inicio propio, y guardar responde 403.

## Risks / Trade-offs

- [El orden de los roles existentes es una suposición] → la regla es fija y se avisa en la documentación.
- [Dos personas arman el inicio del mismo rol a la vez] → gana la última. Se audita y se puede rehacer.
- [Al personalizar con un módulo apagado se pierden sus tarjetas] → la persona las agrega de nuevo.
- [Una tarjeta en pantalla podría tomarse por permiso] → el catálogo no da datos. Las rutas de cada módulo siguen verificando los suyos.

## Migration Plan

1. En `auth`: agregar `orden`, llenarlo según D2 y ponerlo obligatorio y único por persona.
2. En `plataforma`: crear las dos tablas.

Usar los números siguientes al último de `main` al programarlo. Las tablas nuevas empiezan vacías: todos ven el original hasta que alguien cambie algo.
