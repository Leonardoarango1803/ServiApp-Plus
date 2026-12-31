# Propuesta: separar el cese del acceso al sistema

## Why

Quien puede editar al personal puede quitarle el acceso al sistema a otra persona, aunque no gestione usuarios. Le basta cesar al empleado vinculado, o vincular antes a la persona que quiere sacar. Es la parte de personal del issue #17 (hallazgo medio).

El dueño aprobó esta regla el 2026-12-25 dentro de `proteger-usuarios-y-roles`. El cambio que se programó en GitHub salió de una versión anterior y no la incluye. Aquí se recupera, ajustada a lo que ya existe.

## What Changes

- **BREAKING** Vincular un empleado a un usuario, cambiar ese vínculo o quitarlo pide también `CONFIGURACION:USUARIOS`. Sin ese permiso responde 403.
- **BREAKING** El cese quita el acceso solo si quien lo hace podría quitarlo desde Usuarios. Si no, el cese se guarda igual y el acceso no se toca.
- A una persona administradora solo le quita el acceso otra administradora, también al cesarla.
- La respuesta del cese y la ficha del empleado avisan con `accesoPendiente` cuando falta quitar el acceso.
- El acceso que quita un cese queda en la auditoría, igual que desde Usuarios.

Se conserva lo que ya funciona: no se puede cesar a la única persona administradora cuando eso le quitaría el acceso, y cesar a quien no aceptó su invitación la cancela, si quien cesa puede hacerlo.

Fuera de alcance:

- El chat web, la otra parte del issue #17, que tiene su propio cambio.
- Quitar el acceso desde la ficha del empleado con una ruta nueva: se usa la de Usuarios.
- Avisar por correo o en la campana que hay un acceso pendiente.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/personal`: quién vincula un empleado a un usuario, cuándo el cese quita el acceso y el aviso de acceso pendiente.

## Impact

- `auth`: `AdministradoresApi` decide si quien cesa puede quitar el acceso; `CuentasApi.quitarAcceso` no cambia.
- `personal`: `PersonalServicio` al crear, editar, cesar y consultar un empleado. `EmpleadoVista` gana `accesoPendiente`.
- Pruebas que hoy cesan o vinculan con usuarios sin ese permiso.
- `backend/README.md` y los documentos de los prototipos 09 y 12.
- Sin migraciones ni dependencias nuevas.
