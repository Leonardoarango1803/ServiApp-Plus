# Proposal

## Why

Una empresa puede quedarse sin nadie que la administre: hoy nada impide quitarle el rol o el acceso a su única persona administradora. Al diseñar Ajustes (`PROTOTYPE/diseno/12-ajustes/DISENO.md`) aparecieron otros tres vacíos: un rol no se puede borrar, una persona puede quedar sin ningún rol, y quien solo invita personas no puede ver los roles para elegir uno.

Al revisar esto se encontró un quinto: quien solo puede gestionar usuarios también puede asignar el rol Administrador, incluso a sí mismo. Hoy necesita conocer el identificador del rol. Si se le muestra la lista sin cerrar esto, sería inmediato.

## What Changes

- Una empresa siempre conserva al menos una persona administradora activa. Se protege en los tres lugares donde se pierde: cambiar roles, desactivar a la persona y cesar a su empleado. Responde 409 `ULTIMO_ADMINISTRADOR`.
- Solo una persona administradora puede dar o quitar el rol Administrador, y desactivar a otra que lo tenga. También es la única que puede dar un rol que permite editar roles.
- Cesar a un empleado cancela la invitación que su usuario aún no aceptó.
- Se puede borrar un rol que nadie usa. Si alguien lo tiene, responde 409 `ROL_EN_USO` con el número de personas. El rol Administrador no se borra.
- **BREAKING**: invitar a una persona o cambiar sus roles exige al menos un rol. Hoy se acepta una lista vacía.
- Quien tiene `CONFIGURACION:USUARIOS` puede ver la lista de roles. Crear, editar y borrar sigue pidiendo `CONFIGURACION:ROLES`.

Fuera de alcance:
- limitar lo que puede poner en un rol quien tiene `CONFIGURACION:ROLES`: hoy puede agregarle permisos al suyo, así que ese permiso se da solo a personas de confianza;
- agregar solo el permiso de ver cuando un rol tiene otros del mismo módulo;
- una ruta con el catálogo de permisos;
- corregir empresas que ya están sin administrador o personas que ya están sin rol;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `plataforma/autenticacion`: protección de la última persona administradora, quién asigna el rol Administrador, borrado de roles, al menos un rol y consulta de roles.
- `tienda/personal`: el cese de un empleado respeta la protección de la última persona administradora y cancela la invitación pendiente.

## Impact

- Módulo `auth`: `RolesServicio`, `RolesApi`, `UsuariosEmpresaServicio` y sus dos controladores. Una ruta nueva: `DELETE /api/v1/roles/{id}`.
- Módulo `personal`: `PersonalServicio.cesar`.
- Sin migraciones, permisos ni dependencias nuevas.
- Quien hoy envíe `roles: []` recibirá 400. Las pruebas que lo hagan se adaptan.
- Documentación: `backend/README.md` y `PROTOTYPE/diseno/12-ajustes/DISENO.md`.
