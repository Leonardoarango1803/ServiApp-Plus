# Proposal

## Why

Al registrar una empresa desde la plataforma, el equipo escribe la clave del administrador y nada lo obliga a cambiarla. Alguien del equipo sigue conociendo la clave con la que entra el cliente. Pasa lo mismo al crear un operador. El diseño de gestión de empresas (`PROTOTYPE/diseno/02-gestion-de-empresas/DISENO.md`) ya muestra otro flujo: el sistema da el primer acceso y el administrador crea su contraseña al entrar.

## What Changes

- **BREAKING:** al registrar una empresa desde la plataforma, el equipo ya no envía la clave del administrador. Elige cómo se entrega el primer acceso:
  - **por correo** (la opción por defecto): la persona recibe un enlace de un solo uso para crear su contraseña, y nadie del equipo lo ve;
  - **en pantalla**: el sistema genera una clave temporal y la muestra una sola vez, para quien no puede abrir su correo.
- **BREAKING:** crear un operador tampoco recibe una clave. Usa las mismas dos formas de entrega.
- La clave temporal no abre sesión. Solo sirve para crear la contraseña propia, y ese paso deja a la persona dentro.
- El enlace y la clave temporal vencen a las 72 horas, igual que una invitación. El plazo es configurable.
- Si se pierde o vence, solo un operador ADMIN genera otro acceso, y solo mientras la persona no haya creado su contraseña. Los demás roles se lo piden.
- Si el correo ya tiene cuenta, no se genera ningún acceso: la persona entra con su contraseña de siempre.
- La ficha de la empresa y la lista de operadores indican si falta crear la contraseña.

| Acción | ADMIN | VENTAS | SOPORTE |
|---|---|---|---|
| Registrar una empresa y elegir la entrega | Sí | Sí | No |
| Generar otro acceso para una empresa o un operador | Sí | No | No |

Fuera de alcance:
- escribir la clave temporal dentro de un correo, o enviarla por WhatsApp;
- recuperar una contraseña olvidada, que va en el cambio `recuperar-contrasena`, y cambiarla desde el perfil;
- el registro público, donde cada persona ya elige su clave, y las invitaciones, que usan un enlace;
- el operador inicial, que se configura con variables de entorno;
- cambiar el mínimo de 8 caracteres. Sí se corrige que una contraseña de más de 72 bytes, el máximo que admite el cifrado, daba un error interno: ahora responde 400.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities
- `plataforma/autenticacion`: clave temporal, enlace para crear la contraseña y primer ingreso.
- `plataforma/aprovisionamiento-empresas`: el registro desde la plataforma entrega el primer acceso, y qué pasa si el correo ya tiene cuenta.
- `plataforma/administracion-empresas`: estado del acceso del administrador en la ficha y acceso nuevo.
- `plataforma/operadores`: las cuentas de operador nacen con un acceso por crear.

## Impact

- Módulo `auth`: cuentas, inicio de sesión, dos rutas públicas nuevas y la migración de control `V1_30__clave_temporal.sql`.
- Módulo `plataforma`: registro de empresas, ficha, historial y dos rutas nuevas.
- Las cuentas que ya existen no cambian: siguen con su contraseña.
- Las pruebas que registran empresas desde la plataforma deben crear la contraseña antes de entrar. Se resuelve en el ayudante común `PruebaIntegracion`.
- El envío usa `CorreoPlataforma`, que ya manda las invitaciones. Hace falta configurar la página que recibe el enlace.
- No se agregan dependencias.
- Documentación: `backend/README.md`.
