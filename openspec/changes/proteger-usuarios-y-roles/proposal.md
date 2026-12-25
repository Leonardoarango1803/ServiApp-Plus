# Proposal

## Why

Una empresa puede quedarse sin nadie que la administre: hoy nada impide quitarle el rol o el acceso a su única persona administradora. Al diseñar Ajustes (`PROTOTYPE/diseno/12-ajustes/DISENO.md`) aparecieron otros tres vacíos: un rol no se puede borrar, una persona puede quedar sin ningún rol, y quien solo invita personas no puede ver los roles para elegir uno.

Al revisar esto se encontró un quinto: quien solo puede gestionar usuarios también puede asignar el rol Administrador, incluso a sí mismo. Hoy necesita conocer el identificador del rol. Si se le muestra la lista sin cerrar esto, sería inmediato. Hay otros dos caminos al mismo resultado: reactivar a una administradora que ya se había desactivado, o asignarse un rol propio que permite editar roles y ampliarlo después.

El módulo de personal abre un camino parecido, registrado en el issue #17: quien tiene `PERSONAL:EDITAR` puede vincular un empleado a cualquier usuario y cesarlo. Con eso le quita el acceso a la empresa a cualquiera, también a una persona administradora.

## What Changes

- Una empresa siempre conserva al menos una persona administradora activa. Se protege en los tres lugares donde se pierde: cambiar roles, desactivar a la persona y cesar a su empleado. Responde 409 `ULTIMO_ADMINISTRADOR`.
- Solo una persona administradora puede dar o quitar el rol Administrador, y desactivar a otra que lo tenga.
- Solo una persona administradora puede dar un rol que permite editar roles (`CONFIGURACION:ROLES`), y reactivar a quien tiene ese rol o el de Administrador.
- Vincular un empleado a un usuario, cambiar ese vínculo o quitarlo pide también `CONFIGURACION:USUARIOS`.
- El cese quita el acceso solo si quien lo hace podría quitarlo desde Usuarios. Si no, el cese se guarda igual, el acceso no se toca y la respuesta avisa que falta quitarlo (`accesoPendiente`).
- Al cesar a alguien con una invitación pendiente, la invitación se cancela. Hoy queda abierta y podría aceptarla después.
- Se puede borrar un rol que nadie usa. Si alguien lo tiene, responde 409 `ROL_EN_USO` con el número de personas. El rol Administrador no se borra.
- **BREAKING**: invitar a una persona o cambiar sus roles exige al menos un rol. Hoy se acepta una lista vacía.
- Quien tiene `CONFIGURACION:USUARIOS` puede ver la lista de roles. Crear, editar y borrar sigue pidiendo `CONFIGURACION:ROLES`.

Fuera de alcance:
- la otra parte del issue #17, el token del chat web, que va en un cambio propio;
- limitar lo que puede poner en un rol quien tiene `CONFIGURACION:ROLES`: hoy puede agregarle permisos al suyo, así que ese permiso se da solo a personas de confianza;
- agregar solo el permiso de ver cuando un rol tiene otros del mismo módulo;
- una ruta con el catálogo de permisos;
- corregir empresas que ya están sin administrador o personas que ya están sin rol;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `plataforma/autenticacion`: protección de la última persona administradora, quién asigna el rol Administrador y los que permiten editar roles, quién reactiva a quien los tiene, borrado de roles, al menos un rol y consulta de roles.
- `tienda/personal`: quién vincula un empleado a un usuario, y cuándo el cese quita el acceso, con la protección de la última persona administradora.

## Impact

- Módulo `auth`: `RolesServicio`, `RolesApi`, `UsuariosEmpresaServicio` y sus dos controladores. Una ruta nueva: `DELETE /api/v1/roles/{id}`.
- Módulo `personal`: `PersonalServicio`, al crear, editar y cesar empleados. El empleado consultado y el cese agregan el campo `accesoPendiente`.
- Sin migraciones, permisos ni dependencias nuevas.
- Quien hoy envíe `roles: []` recibirá 400. Las pruebas que lo hagan se adaptan.
- Quien edite un empleado vinculado sin enviar su `usuarioId`, y no gestione usuarios, recibirá 403: omitirlo equivale a quitar el vínculo.
- Documentación: `backend/README.md`, y `DISENO.md` de `12-ajustes` y `09-personal-y-planilla` en `PROTOTYPE/diseno`.
