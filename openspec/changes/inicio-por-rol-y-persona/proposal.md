# Proposal

## Why

El inicio diseñado (`PROTOTYPE/diseno/01-inicio-y-menu/DISENO.md`) tiene tres capas: la original del sistema, la de cada rol y la de cada persona. El backend no tiene dónde guardar las dos últimas.

Quien tiene varios roles empieza con el inicio del primero que se le dio (issue #31). La base guarda qué roles tiene cada persona, pero no cuál recibió primero.

## What Changes

- Se guarda el orden en que se dieron los roles a cada persona. El primero es su rol principal.
- Cambiar los roles conserva el orden de los que ya tenía y pone los nuevos al final. Si se le quita el principal, pasa a serlo el siguiente.
- A quienes ya tienen varios roles se les pone primero el de Administrador y después los demás, del rol más antiguo de la empresa al más nuevo. El orden real no se guardó y no se puede recuperar.
- Quien tiene `CONFIGURACION:ROLES` arma el inicio de cada rol: tarjetas, anchos, orden y accesos rápidos. También puede volver al original.
- Cada persona personaliza el suyo y puede volver al de su rol.
- Cambiar el inicio de un rol no toca el de quien ya lo personalizó.
- El sistema da un catálogo de tarjetas y accesos. Cada uno pide un módulo y un permiso: quien no los tiene, no lo ve ni puede agregarlo.
- El original del Administrador es el diseñado. Un rol creado por la empresa empieza con el resumen, las tareas, la agenda y los tres primeros accesos que sus permisos dejan usar.

Fuera de alcance:
- calcular las tareas y la agenda, que va en `tareas-y-agenda-del-inicio`;
- las consultas de datos de las demás tarjetas. El catálogo no da acceso a datos: cada tarjeta usa las rutas de su módulo, con sus permisos;
- elegir a mano el rol principal. Se cambia quitando los roles y volviéndolos a dar;
- que quien administra cambie el inicio de una persona;
- el paisaje, el tema y el logo;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

- `plataforma/inicio-personalizado`: catálogo de tarjetas y accesos, e inicio original, por rol y por persona.

### Modified Capabilities

- `plataforma/autenticacion`: orden de los roles y rol principal.

## Impact

- Módulo `auth`: columna `orden` en `usuario_rol`, `RolesApi` y `UsuariosEmpresaServicio`.
- Módulo `plataforma`, paquete `inicio`: tablas `inicio_rol` e `inicio_usuario`, y las rutas `GET`, `PUT` y `DELETE` de `/api/v1/inicio` y de `/api/v1/roles/{rolId}/inicio`, más `GET /api/v1/inicio/catalogo`.
- Dos migraciones de empresa. Sin permisos ni dependencias nuevas.
- `GET /api/v1/usuarios` da los roles en su orden, con el principal primero. Hoy no garantiza ninguno.
- Se programa sobre `proteger-usuarios-y-roles`, que ya está en `main` de GitHub y cambia las mismas clases. Antes hay que traer esos commits a esta copia.
- Documentación: `backend/README.md` y `DISENO.md` de `01-inicio-y-menu`.
