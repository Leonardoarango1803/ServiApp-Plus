# Design

## Context

Los roles y quién los tiene viven en la base de cada empresa (`rol`, `usuario_rol`). Si la persona está activa, pendiente o desactivada vive en la base de control (`Membresia`). Saber si queda una persona administradora necesita las dos, y ninguna transacción cubre ambas.

El rol Administrador es de sistema: se crea al aprovisionar la empresa, tiene todos los permisos contratados y no se puede editar. Los operadores de soporte no reciben `CONFIGURACION:USUARIOS` ni `CONFIGURACION:ROLES`, así que no entran en estas reglas. La plataforma ya usa el código `ULTIMO_ADMINISTRADOR` para sus operadores.

## Goals / Non-Goals

**Goals:** que ninguna operación deje a una empresa sin administrador, ni siquiera dos a la vez, que gestionar usuarios no permita volverse administrador, y que gestionar personal no permita quitar accesos.

**Non-Goals:** rehacer el modelo de permisos, o decidir qué puede poner en un rol quien edita roles.

## Decisions

### D1. Persona administradora es quien tiene el rol Administrador y una membresía activa

Una invitación pendiente y una persona desactivada no cuentan: ninguna puede entrar a administrar. Un rol propio con los mismos permisos tampoco cuenta, porque se puede editar o borrar en cualquier momento.

### D2. Una sola comprobación, en `auth`, para los tres lugares

| Operación | Ruta |
|---|---|
| Cambiar los roles | `PUT /api/v1/usuarios/{id}/roles` |
| Desactivar a la persona | `PATCH /api/v1/usuarios/{id}/estado` |
| Cesar a su empleado | La del cese, en `personal` |

La comprobación solo actúa si la persona afectada es administradora activa y deja de serlo. Así, una empresa que ya está sin administrador puede seguir operando y corregirlo.

Cancelar una invitación no la necesita, porque una invitación pendiente no cuenta.

### D3. Se bloquea la fila del rol Administrador

Dos personas administradoras podrían quitarse el acceso una a la otra al mismo tiempo. La operación toma un bloqueo de escritura sobre la fila del rol Administrador en la base de la empresa, lee las membresías activas, hace el cambio y recién entonces suelta el bloqueo. La segunda espera y ve el cambio de la primera.

Al desactivar y al cesar, la membresía se confirma en la base de control mientras el bloqueo sigue tomado. Al cambiar roles, la versión de la membresía sube después de confirmar los roles, como hoy, para que ningún token nuevo lleve los permisos viejos.

Descartado: un bloqueo en la base de control. Al cambiar roles se soltaría antes de confirmar en la base de la empresa.

### D4. Solo una persona administradora da o quita el rol Administrador

Se comprueba al invitar, al cambiar roles y al desactivar: si la operación agrega o quita ese rol, o desactiva a quien lo tiene, quien la hace debe tenerlo. Si no, responde 403 `SOLO_ADMINISTRADOR` y nada cambia. Se lee de la base, no del token.

Lo mismo vale para dar control de otra forma. Un **rol de control** es el rol Administrador o cualquiera que tenga `CONFIGURACION:ROLES`, porque quien lo recibe puede ampliarlo hasta tener todos los permisos. Quien hace la operación debe ser administradora para:

| Operación | Rol Administrador | Rol con `CONFIGURACION:ROLES` |
|---|---|---|
| Darlo al invitar o al cambiar roles | Sí | Sí |
| Reactivar a quien lo tiene | Sí | Sí |
| Quitarlo o desactivar a quien lo tiene | Sí | No |

Quitar un rol propio no da poder a nadie, por eso no se limita. Al cambiar roles solo cuentan los que se agregan: si la persona ya tenía uno de control y lo conserva, sus otros roles se pueden cambiar. Al reactivar, la comprobación va antes de activar la membresía.

Los permisos del rol se leen en el momento de la operación. Si después alguien agrega `CONFIGURACION:ROLES` a un rol ya asignado, lo hizo una persona que ya tenía ese permiso, y eso queda fuera de alcance.

El cese laboral no se limita con esta regla, pero sí el acceso que quita. Ver D8.

Al invitar, la comprobación va antes de crear la cuenta y de enviar el correo.

Descartado: limitar también los roles con `CONFIGURACION:USUARIOS`. Con estas reglas, ese permiso no alcanza para conseguir un rol de control.

Descartado: impedir que se asigne cualquier permiso que uno no tiene. Es más completo, pero impediría que quien gestiona usuarios asigne el rol Cajero sin poder vender.

### D5. Un rol en uso no se borra

Cuentan todas las personas que lo tienen, también las pendientes y las desactivadas, porque una desactivada puede volver. La respuesta 409 `ROL_EN_USO` dice cuántas son. La base ya lo impide con la clave foránea de `usuario_rol`: si alguien recibe el rol justo mientras se borra, ese rechazo se responde también como `ROL_EN_USO`.

Descartado: borrar y pasar a las personas a otro rol en el mismo paso. Cambiaría permisos de varias personas sin verlas una por una.

El borrado se registra en la auditoría como `ROLES.ROL_ELIMINADO`, con el nombre y los permisos que tenía.

### D6. Al menos un rol

`roles` vacío responde 400 indicando el campo. Cancelar una invitación sigue quitando los roles por dentro, sin pasar por esta regla.

### D7. Ver los roles con cualquiera de los dos permisos

`GET /api/v1/roles` acepta `CONFIGURACION:ROLES` o `CONFIGURACION:USUARIOS`, con la misma respuesta. Quien asigna un rol necesita saber qué permite. Las demás rutas de roles no cambian.

### D8. Gestionar personal no quita accesos

Cesar es un acto laboral y quitar el acceso es gestionar usuarios. El cese hace las dos cosas solo si quien cesa podría hacer la segunda desde Usuarios:

| Quien cesa | Persona vinculada | Cese | Acceso |
|---|---|---|---|
| Sin `CONFIGURACION:USUARIOS` | Cualquiera | Se guarda | No se toca |
| Con `CONFIGURACION:USUARIOS`, sin ser administradora | Tiene el rol Administrador | Se guarda | No se toca |
| Con `CONFIGURACION:USUARIOS`, sin ser administradora | Las demás | Se guarda | Se quita |
| Administradora | Cualquiera | Se guarda, salvo D2 | Se quita |

La protección de D2 solo aplica cuando el cese quitaría el acceso.

Si el acceso no se toca, `accesoPendiente` vale `true` en la respuesta del cese y al consultar a ese empleado, mientras esté cesado y su usuario siga activo o invitado. Se calcula al consultar, sin columna nueva, y no se incluye en la lista de empleados para no consultar la base de control por cada fila. Quien gestiona usuarios lo completa desde Usuarios.

Si la persona tiene una invitación pendiente y quien cesa puede quitar el acceso, la invitación se cancela como en Usuarios. Desactivar la membresía no la cierra.

Cambiar `usuarioId` pide `CONFIGURACION:USUARIOS`, al crear y al editar. Se compara con el valor guardado: enviar el mismo no pide nada. Sin esta parte, alguien podría vincular a otra persona y esperar a que una administradora la cese, o quitar el vínculo para que nadie vea el acceso pendiente. Responde 403, como cualquier permiso que falta.

La decisión vive en `auth`, junto a las demás reglas, y `personal` solo la llama. El acceso quitado por un cese se registra en la auditoría como `USUARIOS.USUARIO_DESACTIVADO`, igual que desde Usuarios.

Descartado: rechazar el cese completo si falta el permiso. Impediría registrar una baja laboral a tiempo, y llevaría a quitar el vínculo para poder cesar.

## Risks / Trade-offs

- [Un cese deja el acceso abierto porque quien lo hizo no gestiona usuarios] → La respuesta y la ficha del empleado lo indican. En el prototipo, el rol Encargado de personal ya incluye `CONFIGURACION:USUARIOS`, así que en el caso normal se quita al momento.

- [La única persona administradora no puede cesar a su propio empleado] → El mensaje pide nombrar antes a otra. Es preferible a dejar la empresa sin administrador.
- [Quien tiene `CONFIGURACION:ROLES` aún puede ampliar su propio rol] → Queda fuera de alcance y se documenta en `backend/README.md`.
- [Una integración envía `roles: []`] → Aún no hay frontend en producción que lo haga. Se anota en el README.

## Migration Plan

Sin migración de datos.
