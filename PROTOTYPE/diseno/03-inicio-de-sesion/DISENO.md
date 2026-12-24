# Inicio de sesión y recuperación

Prototipo navegable: abrir [index.html](index.html) en el navegador. Cualquier correo y contraseña sirven. El botón "Prototipo" no es parte del producto: elige qué pasa al entrar o recuperar, pide el código y cambia la hora. Los botones con borde punteado tampoco son del producto.

## Idea

El paisaje de la calle ocupa toda la pantalla y el formulario va en una hoja líquida. Al tocar "Olvidé mi contraseña", la hoja fluye al otro lado sin cambiar de página. En celular sube, cubre la pantalla y vuelve a bajar. Los locales se abren a medida que la persona avanza, y al entrar se abren los seis.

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
| Clave temporal | Crea su contraseña y entra |
| Clave temporal vencida | Aviso para pedir un enlace u otro acceso |
| Contraseña olvidada | Correo, aviso de envío, enlace, contraseña nueva y vuelta a iniciar sesión |
| Enlace de primer acceso | Crea su contraseña y luego inicia sesión |
| Enlace vencido o usado | Aviso y botón para pedir otro |

## Reglas

- El mensaje de error es igual si falla el correo, la contraseña o la cuenta está bloqueada. Al recuperar tampoco se dice si el correo tiene cuenta.
- Después de cinco fallos, el mensaje sugiere esperar 15 minutos o crear otra contraseña. Los cuenta la pantalla, así que no revela si la cuenta existe.
- El enlace se puede volver a pedir cada 60 segundos. El máximo de 3 por hora lo aplica el servidor.
- Crear una contraseña desde un enlace no abre sesión. Con la clave temporal sí.
- Al abrir un enlace, la página debe quitar el token de la dirección del navegador.
- La marca es siempre ServiApp Plus: antes de entrar no se sabe a qué empresa pertenece la persona.
- Sin animación, si la persona pidió menos movimiento.

## Por definir

- **Código de verificación y teléfono:** tu nota pide 2FA e ingreso con número de teléfono. El código está diseñado, pero apagado: el backend no tiene ninguna de las dos funciones y necesitan su propuesta. Los 10 minutos de vigencia son un ejemplo.
- **Backend de contraseñas:** la clave temporal, el primer acceso y la recuperación están aprobados y sin programar (`openspec/changes/clave-temporal/` y `openspec/changes/recuperar-contrasena/`).
- **Logo en la lista de empresas:** al iniciar sesión, el backend solo devuelve la razón social y el estado. Falta agregar el nombre comercial y el logo.
- **Operador que también tiene una empresa:** falta decidir si elige entre Gestión y su empresa al entrar.
- **Sin diseñar:** aceptar una invitación y registrar una empresa desde la web.
