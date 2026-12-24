# Proposal

## Why

Si un cliente olvida su contraseña, hoy no tiene cómo recuperarla y el equipo tampoco puede ayudarlo. La única salida sería tocar la base de datos, que es lenta y riesgosa.

## What Changes

- Quien olvidó su contraseña escribe su correo y recibe un enlace para crear otra. El enlace vence en 1 hora y sirve una sola vez.
- La respuesta es igual exista o no la cuenta, para no revelar qué correos están registrados.
- Un operador ADMIN puede pedir que se envíe ese enlace al administrador inicial de una empresa o a otro operador. No ve el enlace ni puede cambiar el correo de destino.
- Al crear la contraseña nueva se cierran todas las sesiones abiertas de esa cuenta y se avisa por correo.
- El enlace, su tabla y la ruta que lo recibe son los del cambio `clave-temporal`, que va primero.

Fuera de alcance:
- enviar una contraseña temporal por correo: quedaría escrita en el buzón, y el enlace resuelve lo mismo;
- recuperar la cuenta de quien también perdió el acceso a su correo;
- que el equipo envíe el enlace a otros usuarios de una empresa, que pueden pedirlo ellos mismos;
- cambiar la contraseña desde el perfil y el segundo factor.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities
- `plataforma/autenticacion`: recuperación de la contraseña por correo.
- `plataforma/administracion-empresas`: envío del enlace al administrador de una empresa.
- `plataforma/operadores`: envío del enlace a otro operador.

## Impact

- Módulo `auth`: una ruta pública, límite de envíos por cuenta y aviso de contraseña cambiada.
- Módulo `plataforma`: dos rutas para ADMIN y un tipo más en el historial.
- Necesita el correo saliente configurado. No se agregan dependencias.
- Efecto útil: abrir el enlace verifica el correo. Un cliente del registro público que recupera su contraseña ya puede tener otra empresa registrada por el equipo.
- Documentación: `backend/README.md`.
