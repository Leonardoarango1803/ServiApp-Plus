# Inicio de sesión, recuperación e invitaciones

Prototipo navegable: abrir [index.html](index.html) en el navegador. Cualquier correo y contraseña sirven. El botón "Prototipo" no es parte del producto: elige qué pasa al entrar o recuperar, pide el código, cambia la hora y abre una invitación. Los botones con borde punteado tampoco son del producto.

## Idea

El paisaje de la calle ocupa toda la pantalla y el formulario va en una hoja líquida. Al tocar "Olvidé mi contraseña", la hoja fluye al otro lado sin cambiar de página. En celular sube, cubre la pantalla y vuelve a bajar. Los locales se abren a medida que la persona avanza, y al entrar se abren los seis.

En una invitación, del cielo cuelga el fotocheck que la persona tiene en blanco en [Ajustes](../12-ajustes/DISENO.md). Al aceptar gira y sale impreso con su color, y se abren los seis locales.

| Decisión | Referencia |
|---|---|
| Iniciar sesión y recuperar en una misma vista que se desliza | [Login y recuperación](../../escritorio/autenticacion/REFERENCIAS.md) |
| Las casillas del código giran como pétalos mientras se comprueba | [Código de verificación](../../movil/autenticacion/REFERENCIAS.md) |
| Al entrar, el color de la carga cubre la pantalla y sigue la carga con la marca | [Inicio y menú](../01-inicio-y-menu/DISENO.md) |

## Recorridos

| Caso | Qué ve la persona |
|---|---|
| Una empresa | Entra directo a su inicio |
| Varias empresas | Elige una. La suspendida avisa que solo podrá consultar; la que se está creando no se puede elegir |
| Equipo de ServiApp Plus | Entra a [Gestión de empresas](../02-gestion-de-empresas/DISENO.md) |
| Equipo que también tiene su empresa | Elige a dónde entrar: Gestión de empresas o su empresa |
| Su tienda se está preparando | Aviso y botón para ver si ya está lista |
| Sin acceso a ninguna empresa | Se le dice que pida acceso a quien administra, o que cree su tienda. En la aplicación es una sola pantalla con la anterior: el backend no distingue los dos casos |
| Clave temporal | Crea su contraseña y entra |
| Clave temporal vencida | Aviso para pedir un enlace u otro acceso |
| Contraseña olvidada | Correo, aviso de envío, enlace, contraseña nueva y vuelta a iniciar sesión |
| Enlace de primer acceso | Crea su contraseña y luego inicia sesión |
| Enlace vencido o usado | Aviso y botón para pedir otro |
| Invitación, sin cuenta | Abre el correo, ve a qué empresa y con qué rol entra, crea su contraseña, acepta e inicia sesión |
| Invitación, con cuenta | Solo acepta y sigue usando su contraseña. Al entrar, la empresa nueva dice "Acabas de unirte" |
| Invitación vencida, usada o cancelada | Aviso para pedir otra a quien la invitó |

## Reglas

- El mensaje de error es igual si falla el correo, la contraseña o la cuenta está bloqueada. Al recuperar tampoco se dice si el correo tiene cuenta.
- Después de cinco fallos, el mensaje sugiere esperar 15 minutos o crear otra contraseña. Los cuenta la pantalla, así que no revela si la cuenta existe.
- Sin internet, o con muchos intentos seguidos desde la misma conexión, el formulario lo dice y conserva lo escrito.
- El enlace se puede volver a pedir cada 60 segundos. El máximo de 3 por hora lo aplica el servidor.
- Crear una contraseña desde un enlace no abre sesión. Con la clave temporal sí. Aceptar una invitación tampoco la abre.
- La invitación vence a las 72 horas y sirve una vez. Si venció, se usó, la cancelaron o no existe, el aviso es el mismo.
- El correo de la invitación no se puede cambiar.
- Mientras no acepta, se usa el nombre que escribió quien invitó. Después, el de su cuenta.
- Al abrir un enlace, la página debe quitar el token de la dirección del navegador. Si se recarga, pide abrir otra vez el enlace.
- El primer acceso y la recuperación usan la misma página, con el título "Crea tu contraseña": el enlace no dice cuál es.
- Si en ese navegador está abierta la sesión de otra persona, la página avisa y la cierra después de guardar.
- Quien no tiene cuenta va a [crear su tienda](../17-web-publica/DISENO.md).
- La marca es siempre ServiApp Plus: antes de entrar no se sabe a qué empresa pertenece la persona.
- Sin animación, si la persona pidió menos movimiento.

## Por definir

- **Código de verificación y teléfono:** tu nota pide 2FA e ingreso con número de teléfono. El código está diseñado, pero apagado: el backend no tiene ninguna de las dos funciones y necesitan su propuesta. Los 10 minutos de vigencia son un ejemplo.
- **Contraseñas:** ya funcionan en la aplicación web (`openspec/changes/archive/2026-12-31-pantallas-de-contrasena`).
- **Logo en la lista de empresas:** al iniciar sesión, el backend solo devuelve la razón social y el estado. Falta agregar el nombre comercial y el logo.
- **Operador que también tiene una empresa:** ya está decidido que elige al entrar. El backend ya entrega lo necesario: el inicio de sesión devuelve sus empresas y su token dice si es del equipo.
- **Ver la invitación antes de aceptarla:** el servidor solo tiene la ruta para aceptar. Falta una que, con el enlace, diga la empresa, el nombre, el correo, el rol, la sede y si hace falta contraseña. Sin ella la página no puede mostrar nada de esto.
- **Fecha del correo de invitación:** hoy sale en hora UTC, cinco horas adelantada para Lima. El diseño usa la hora local con el día escrito.
