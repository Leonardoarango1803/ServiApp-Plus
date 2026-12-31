# Diseño: separar el cese del acceso al sistema

## Context

Leído en el código de `main` de GitHub (`ab59d69`):

- `PersonalServicio.aplicar` guarda el `usuarioId` recibido al crear y al editar. Solo revisa que el usuario pertenezca a la empresa y no esté vinculado a otro empleado activo.
- `PersonalServicio.cesar` llama a `exigirOtraAdministradora` y a `quitarAcceso` para todo empleado vinculado. No mira los permisos de quien cesa.
- Las rutas de empleados piden solo `PERSONAL:EDITAR`.
- Desde Usuarios, `comprobarDesactivacion` y `comprobarCambioDeRoles` sí exigen ser administradora para tocar a otra. El cese no pasa por ellas.
- El acceso que quita un cese no se registra como `USUARIOS.USUARIO_DESACTIVADO`.

## Goals / Non-Goals

**Goals:** que Personal no dé un camino para quitar accesos que Usuarios no permitiría.

**Non-Goals:** impedir bajas laborales; cambiar las reglas de Usuarios.

## Decisions

### D1. El cese se guarda siempre; el acceso, según quien cesa

| Quien cesa | Persona vinculada | Cese | Acceso |
|---|---|---|---|
| Sin `CONFIGURACION:USUARIOS` | Cualquiera | Se guarda | No se toca |
| Con `CONFIGURACION:USUARIOS`, sin ser administradora | Tiene el rol Administrador | Se guarda | No se toca |
| Con `CONFIGURACION:USUARIOS`, sin ser administradora | Las demás | Se guarda | Se quita |
| Administradora | Cualquiera | Se guarda, salvo la única administradora | Se quita |

La protección de la única administradora aplica solo cuando el cese le quitaría el acceso. Si no se lo quita, la empresa no se queda sin administradora.

Descartado: rechazar el cese completo si falta el permiso. Impediría registrar una baja a tiempo.

El acceso de soporte de la plataforma excluye `CONFIGURACION:USUARIOS`, así que un cese hecho por soporte tampoco quita accesos.

### D2. La decisión vive en `auth`

`AdministradoresApi` gana un método que toma el turno con el bloqueo del rol Administrador y responde si quien hace la solicitud puede quitar el acceso a esa persona. `personal` solo lo llama. Así la regla no se repite, y un cambio de roles simultáneo espera su turno.

Con acceso permitido, el orden es el de hoy: comprobar que queda otra administradora, cesar, quitar el acceso y, si ya no pertenece a la empresa, quitarle los roles. Una invitación pendiente sigue la misma tabla: si quien cesa no puede quitar el acceso, no se cancela.

### D3. Cambiar el vínculo pide gestionar usuarios

Se compara el `usuarioId` recibido con el guardado, antes de cambiar nada. Enviar el mismo no pide permiso; ponerlo, cambiarlo o quitarlo, sí. Al crear, solo lo pide si viene uno.

Sin esta parte, alguien podría vincular a otra persona y esperar a que una administradora la cese, o quitar el vínculo para que nadie vea el acceso pendiente.

La edición reemplaza todos los datos, así que no enviar `usuarioId` equivale a quitarlo y responde 403. Descartado: tomar la ausencia como "sin cambios", porque quien sí tiene permiso no podría quitar el vínculo.

El permiso se revisa después de la sede: un empleado de otra sede sigue respondiendo como hoy.

### D4. `accesoPendiente` se calcula al consultar

Vale `true` cuando el empleado está cesado y su usuario sigue activo o invitado en la empresa. Va en la respuesta del cese y en la ficha. En la lista de empleados no se incluye, para no consultar la base de control por cada fila.

Si la persona sigue trabajando con otra ficha activa y el mismo usuario, no hay nada pendiente: vale `false`.

Quien gestiona usuarios lo completa desde Usuarios, con las rutas de hoy. No hay columna nueva.

### D5. Auditoría

El acceso quitado por un cese se registra como `USUARIOS.USUARIO_DESACTIVADO`, y una invitación cancelada, como `USUARIOS.INVITACION_CANCELADA`. Si el acceso no se toca, no se registra ninguno de los dos.

## Correcciones de la revisión de seguridad

- Vincular o desvincular de una ficha a una persona administradora exige ser administradora (`AdministradoresApi.comprobarVinculo`, con el turno del rol). Si no, quien gestiona usuarios podría dejarla vinculada para que otra persona, al cesar esa ficha, le quitara el acceso.
- Si el cese quitó el acceso, `accesoPendiente` es falso sin volver a leer la base de control. Si no lo quitó y esa base no responde, el cese se guarda igual y `accesoPendiente` queda sin valor.
- Quedan abiertos: la auditoría del acceso quitado se pierde si el cese falla después, y el código de auditoría se decide con lecturas previas a quitar el acceso.

## Risks / Trade-offs

- [Un cese deja el acceso abierto porque quien lo hizo no gestiona usuarios] → La respuesta y la ficha lo avisan. En el prototipo, el rol Encargado de personal ya incluye `CONFIGURACION:USUARIOS`.
- [Los ceses anteriores a este cambio] → Ya quitaron el acceso; no hay nada que corregir.
- [Una pantalla que edita sin enviar el `usuarioId` recibirá 403] → Aún no hay pantallas en producción. Se anota en el README.

## Migration Plan

Sin migración de datos. Para volver atrás basta revertir el commit.
