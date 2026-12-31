# Design

## Context

- `POST /api/v1/auth/invitaciones/aceptacion {token, clave}` acepta. Exige `clave` si el correo de la cuenta nunca se verificó, y responde 410 `INVITACION_NO_VIGENTE` en todo lo que no sirve.
- La invitación guarda el nombre que escribió quien invitó. El rol está en la base de cada empresa, no en la de control.
- `pantallas-de-contrasena` dejó listas las piezas que hacen falta: tomar el token del enlace y quitarlo de la dirección, el formulario de contraseña y la salida cuando hay otra sesión abierta.

## Goals / Non-Goals

**Goals:** que una persona invitada entienda a dónde entra, acepte desde su celular e inicie sesión.

**Non-Goals:** cambiar quién puede invitar, cuánto dura una invitación o cómo se acepta.

## Decisions

### D1. Ver la invitación

`POST /api/v1/auth/invitaciones/consulta {token}` → `{empresa, nombre, correo, roles, vence, requiereClave}`.

- Es `POST` para que el token no quede en la dirección ni en los registros.
- Usa la misma comprobación que aceptar: lo que se ve se puede aceptar, y lo demás da el mismo 410. Así no se distingue una vencida de una que no existe.
- Entra en el límite por IP de las rutas de acceso. No cambia nada ni gasta el enlace.
- `nombre` es el que escribió quien invitó, nunca el que la persona guardó en su cuenta. `requiereClave` es verdadero si el correo de la cuenta nunca se verificó, y solo lo sabe quien tiene el enlace que llegó a ese correo.
- `empresa` es la razón social, como en el correo y en la lista de empresas.
- Si no se pueden leer los roles, responde sin ellos y la persona puede aceptar igual. Si la base de la empresa no contesta a tiempo, la página avisa y deja intentar otra vez.
- Aceptar responde además `claveCreada`. Es falso cuando el correo se verificó después de abrir la página: la contraseña escrita no se guarda y no se le puede decir que entre con ella.

Descartado: poner esos datos en el enlace. Quedarían a la vista y desactualizados si el rol cambia.

### D2. La página

Reutiliza la forma de abrir el enlace de `/contrasena`: token en memoria, fuera de la dirección y del historial, y aviso si se recarga. `INVITACIONES_URL_ACEPTACION` se configura terminada en `#`.

- **Sin cuenta, o con una cuyo correo nunca se verificó:** correo a la vista, sin poder cambiarlo, y la contraseña dos veces. Avisa que, si ya usaba otra contraseña, la nueva la reemplaza y se cierran sus sesiones. El texto es el mismo en los dos casos.
- **Con cuenta verificada:** "Ya tienes una cuenta con este correo. Seguirás usando tu misma contraseña" y el botón para aceptar.
- **Corte al aceptar:** no se sabe si quedó aceptada. La página avisa y deja repetir: si la invitación sigue vigente, queda aceptada; si ya no sirve, le dice que pruebe a iniciar sesión.

### D3. Aceptar no abre una sesión ni toca la de otra persona

Al terminar aparece "Ya eres parte de …" con el botón para iniciar sesión. Si hay una sesión abierta en ese navegador, se ofrece cerrarla o seguir en ella, como en las pantallas de contraseña. Solo se cierran las sesiones de la propia cuenta, cuando se le crea o reemplaza la contraseña. La de otra persona sigue: aquí no hay riesgo de que alguien siga trabajando en una cuenta que no eligió.

### D4. Hora de los correos

Un solo formato para los tres correos, en la zona de operación que el sistema ya usa (`Fechas.ZONA`, Lima) y con el día escrito. Sin el año, porque ninguno vence después de tres días.

### D5. Fotocheck

Se dibuja con el nombre, el rol y la empresa de la invitación. Es decoración: lo que dice también está en el texto. Sin animación si la persona pidió menos movimiento.

## Risks / Trade-offs

- **[Una ruta pública más]** → Solo responde con un token vigente, que es aleatorio y largo, y comparte el límite por IP.
- **[Quien reenvía su correo de invitación muestra sus datos]** → Ya podía entregar la invitación completa con el mismo enlace.
- **[Una invitación a la persona equivocada muestra la razón social y el rol]** → Es lo mismo que ya dice el correo, más el rol.

## Migration Plan

Sin migración de datos. Los enlaces enviados antes de publicar siguen sirviendo. Primero se publica la web y después se configura `INVITACIONES_URL_ACEPTACION`.

## Open Questions

Ninguna.
