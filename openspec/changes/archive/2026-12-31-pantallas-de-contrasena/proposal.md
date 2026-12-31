# Proposal

## Why

El sistema ya entrega un primer acceso y ya envía enlaces para recuperar la contraseña, pero la aplicación web no tiene dónde usarlos. Hoy un cliente nuevo no puede completar su primer ingreso, y quien olvida su contraseña no encuentra cómo pedir otra.

## What Changes

- **Olvidé mi contraseña:** la entrada muestra ese botón. La persona escribe su correo y ve que, si tiene una cuenta, recibirá un enlace. Puede pedir otro a los 60 segundos.
- **Crea tu contraseña, desde el enlace del correo:** la misma página sirve para el primer acceso y para la recuperación. Al guardar, la persona vuelve a la entrada con un aviso e inicia sesión.
- **Crea tu contraseña, con la clave temporal:** si alguien entra con la clave que le dictó el equipo, la aplicación le pide crear la suya y entra directo.
- **Clave temporal vencida o enlace que ya no sirve:** la pantalla lo dice y ofrece pedir un enlace nuevo.
- **Tienda recién registrada:** mientras se prepara, la pantalla lo explica y deja revisar otra vez. Antes decía que la persona no tenía acceso a ninguna empresa.
- Tras cinco intentos fallidos, la entrada sugiere esperar 15 minutos o crear otra contraseña.

Se sigue el diseño aprobado en `PROTOTYPE/diseno/03-inicio-de-sesion`, con la hoja que se desliza y los locales que se abren.

Fuera de alcance:
- aceptar invitaciones: falta la ruta para ver la invitación antes de aceptarla;
- las pantallas del equipo para generar un acceso o enviar un enlace, que van en Gestión de empresas;
- el código de verificación y el ingreso con teléfono;
- cambiar la contraseña desde el perfil;
- la hora de los correos, que hoy sale en UTC, cinco horas adelantada para Lima. Es un cambio del backend y conviene hacerlo junto con el de las invitaciones.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities
- `aplicacion/acceso`: pedir un enlace, crear la contraseña desde el enlace o con la clave temporal, el aviso de tienda en preparación y la sugerencia tras varios intentos.

## Impact

- Solo `frontend/`: tres pantallas en `src/modulos/acceso`, la sesión (`src/api/sesion.ts`), la hoja líquida (`src/base/HojaLiquida.tsx`) y las rutas `/recuperar` y `/contrasena`. Sin dependencias nuevas.
- El backend no cambia, así que no hace falta repetir su suite. Se prueba contra el backend real.
- Al publicar, `CONTRASENA_URL_ENLACE` debe apuntar a la página nueva (ver D2 en `design.md`).
- Documentación: `backend/README.md`, `frontend/README.md`, `docs/PLAN-FRONTEND.md` y el `DISENO.md` del prototipo.
