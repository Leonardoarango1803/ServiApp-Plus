# Design

## Context

Los roles y quién los tiene viven en la base de cada empresa (`rol`, `usuario_rol`). Si la persona está activa, pendiente o desactivada vive en la base de control (`Membresia`). Saber si queda una persona administradora necesita las dos, y ninguna transacción cubre ambas.

El rol Administrador es de sistema: se crea al aprovisionar la empresa, tiene todos los permisos contratados y no se puede editar. Los operadores de soporte no reciben `CONFIGURACION:USUARIOS` ni `CONFIGURACION:ROLES`, así que no entran en estas reglas. La plataforma ya usa el código `ULTIMO_ADMINISTRADOR` para sus operadores.

## Goals / Non-Goals

**Goals:** que ninguna operación deje a una empresa sin administrador, ni siquiera dos a la vez, y que gestionar usuarios no permita volverse administrador.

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

Quien gestiona usuarios retiene así una conexión de la empresa mientras pide una de control. Por eso elegir empresa y renovar la sesión leen los permisos fuera de su transacción de control: pedirlas en el orden contrario permitiría que varias solicitudes a la vez se esperaran entre sí y agotaran las conexiones de control, que comparten todas las empresas. La auditoría del ingreso se guarda después de soltar la conexión de control, por el mismo motivo.

Cancelar una invitación y cambiar roles leen la membresía con el bloqueo ya tomado: si no, una solicitud simultánea podría cambiarla en medio.

Descartado: un bloqueo en la base de control. Al cambiar roles se soltaría antes de confirmar en la base de la empresa.

### D4. Solo una persona administradora da o quita el rol Administrador

Se comprueba al invitar, al reenviar o cancelar una invitación, al cambiar roles, al desactivar y al reactivar: si la operación agrega o quita ese rol, o desactiva o reactiva a quien lo tiene, quien la hace debe ser una persona administradora activa. Reactivar cuenta porque devuelve todo el poder del rol, contra la decisión de quien la desactivó. Si no, responde 403 `SOLO_ADMINISTRADOR` y nada cambia. Se lee de la base, no del token.

La misma exigencia vale para dar un rol que incluye `CONFIGURACION:ROLES`: quien lo recibe puede sumarle cualquier permiso, así que equivale casi a ser administradora. También para reactivar o reenviar la invitación a quien lo conserva, que es devolvérselo. Quien ya lo tiene lo conserva al cambiar sus otros roles.

El cese queda fuera de esta regla. Es un acto laboral con su propio permiso, y no da poder a nadie.

Al invitar, la comprobación va antes de crear la cuenta y de enviar el correo.

Descartado: impedir que se asigne cualquier permiso que uno no tiene. Es más completo, pero impediría que quien gestiona usuarios asigne el rol Cajero sin poder vender.

Si la persona cesada aún no aceptó su invitación, el cese la cancela y le quita los roles. Desactivar la membresía no bastaba: el enlace seguía sirviendo y, al aceptarlo, quedaba activa.

### D5. Un rol en uso no se borra

Cuentan todas las personas que lo tienen, también las pendientes y las desactivadas, porque una desactivada puede volver. La respuesta 409 `ROL_EN_USO` dice cuántas son. La base ya lo impide con la clave foránea de `usuario_rol`: si alguien recibe el rol justo mientras se borra, ese rechazo se responde también como `ROL_EN_USO`.

Descartado: borrar y pasar a las personas a otro rol en el mismo paso. Cambiaría permisos de varias personas sin verlas una por una.

El borrado se registra en la auditoría como `ROLES.ROL_ELIMINADO`, con el nombre y los permisos que tenía.

### D6. Al menos un rol

`roles` vacío responde 400 indicando el campo. Cancelar una invitación sigue quitando los roles por dentro, sin pasar por esta regla.

### D7. Ver los roles con cualquiera de los dos permisos

`GET /api/v1/roles` acepta `CONFIGURACION:ROLES` o `CONFIGURACION:USUARIOS`, con la misma respuesta. Quien asigna un rol necesita saber qué permite. Las demás rutas de roles no cambian.

## Risks / Trade-offs

- [Un cese se rechaza porque el empleado es la única persona administradora] → El mensaje pide nombrar antes a otra. Es preferible a dejar la empresa sin administrador.
- [Quien tiene `CONFIGURACION:ROLES` aún puede ampliar su propio rol] → Queda fuera de alcance y se documenta en `backend/README.md`.
- [Una integración envía `roles: []`] → Aún no hay frontend en producción que lo haga. Se anota en el README.

## Migration Plan

Sin migración de datos.
