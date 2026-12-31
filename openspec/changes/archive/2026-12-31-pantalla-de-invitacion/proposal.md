# Proposal

## Why

Quien administra una empresa ya puede invitar a su equipo por correo, pero el enlace no lleva a ninguna parte: falta la página para aceptarla. Un cliente no puede sumar a sus cajeros. Además, la página no podría decir quién invita ni con qué rol, porque el sistema solo tiene la ruta para aceptar.

El correo de invitación dice hasta cuándo sirve en hora UTC, cinco horas adelantada para Lima. Quien confíe en esa hora puede llegar tarde.

## What Changes

**Backend**
- Ruta pública para ver una invitación con su enlace: empresa, nombre, correo, rol, hasta cuándo sirve y si hace falta crear una contraseña. Verla no la gasta.
- Los correos con vencimiento dicen la hora de Lima con el día escrito, por ejemplo "sábado 26 de diciembre a las 6:20 p. m.". Son la invitación, el primer acceso y la recuperación.

**Aplicación web**
- Página `/invitacion`: a qué empresa entra la persona y con qué rol. Si no tiene cuenta, crea su contraseña. Si ya tiene, solo acepta.
- Al aceptar, ve que ya es parte de la empresa y pasa a iniciar sesión.
- Una invitación vencida, usada, cancelada o que no existe muestra el mismo aviso: pedir otra a quien la invitó.
- El fotocheck del prototipo: cuelga en blanco y, al aceptar, gira y sale con su color.

Fuera de alcance:
- la pantalla para invitar, reenviar o cancelar, que va en Ajustes. Hasta entonces se invita con la API;
- la lista "podrás vender, cobrar…" de la bienvenida: pide traducir cada permiso a una frase, y conviene hacerlo junto con la pantalla de roles de Ajustes;
- la sede en la que empieza: hoy siempre es la principal y no agrega nada;
- el logo de la empresa: va con el logo en la lista de empresas;
- que la empresa recién aceptada diga "Acabas de unirte" al elegir empresa;
- la sesión que no se cierra al entrar con una clave temporal (#66).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities
- `plataforma/autenticacion`: ver una invitación antes de aceptarla y la hora de los correos.
- `aplicacion/acceso`: aceptar una invitación.

## Impact

- Módulo `auth`: `AuthController`, `InvitacionesServicio`, `CuentasApi`, `ConfiguracionSeguridad` y los textos de los correos. El formato de la fecha va en `compartido`. Sin migraciones, permisos ni dependencias nuevas.
- `frontend/`: una pantalla en `src/modulos/acceso` y el contrato regenerado.
- Al publicar, `INVITACIONES_URL_ACEPTACION` debe terminar en `/invitacion#`, como la de la contraseña.
- Documentación: los dos README, el `DISENO.md` 03 y `docs/PLAN-FRONTEND.md`.
