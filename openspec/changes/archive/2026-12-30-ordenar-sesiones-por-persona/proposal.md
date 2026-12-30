# Propuesta: Ordenar las sesiones de una misma persona

## Why

Entrar, renovar, cambiar la contraseña y cerrar todas las sesiones de una persona no se esperan entre sí. Si dos coinciden casi en el mismo instante, puede quedar abierta una sesión que debía cerrarse, o guardarse un dato viejo de la cuenta. Lo encontró la revisión de seguridad de `entrar-a-la-aplicacion` (issue #64).

## What Changes

- Las operaciones sobre la cuenta y las sesiones de una misma persona van una después de la otra. Las de personas distintas no se esperan.
- Al entrar, la cuenta se vuelve a mirar antes de entregar la sesión: si la contraseña cambió o la cuenta se desactivó mientras tanto, se rechaza como cualquier credencial inválida.
- Guardar un cambio de la cuenta escribe solo lo que cambió.

No cambian las rutas, los códigos de respuesta ni la base de datos.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `plataforma/autenticacion`: agrega el orden entre operaciones de una misma persona y la comprobación final al entrar.

## Impact

- **Backend:** módulo `auth` (`AutenticacionServicio`, `CuentasApi`, `RegistroIntentos`, `Usuario` y sus repositorios). Sin migración.
- **Frontend:** ninguno.
- **Otras propuestas:** `clave-temporal` y `recuperar-contrasena` también cambian la contraseña y deben usar el mismo turno. Conviene programar esta antes.
