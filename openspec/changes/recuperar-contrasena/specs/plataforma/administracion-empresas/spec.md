# Delta: plataforma/administracion-empresas

## ADDED Requirements

### Requirement: Enlace de recuperación para el administrador de una empresa
Solo un operador ADMIN SHALL poder pedir, con un motivo, que se envíe un enlace de recuperación al administrador inicial de una empresa. El enlace MUST salir únicamente al correo de su cuenta, y la respuesta MUST NOT incluirlo. El historial SHALL registrar el operador y el motivo. Si la persona aún no creó su contraseña, el sistema MUST responder 409 `ACCESO_PENDIENTE`; al superar el máximo por hora, 429 `DEMASIADOS_ENVIOS`.

#### Scenario: Cliente que pide ayuda
- **WHEN** un operador ADMIN pide el enlace para una administradora con motivo "Llamó porque olvidó su contraseña"
- **THEN** ella recibe el enlace en su correo, el operador solo ve a qué correo se envió y el historial registra el evento RECUPERACION

#### Scenario: Soporte y Ventas no envían enlaces
- **WHEN** un operador SOPORTE o VENTAS pide el enlace para el administrador de una empresa
- **THEN** el sistema responde 403 y no se envía nada

#### Scenario: Administrador que todavía no crea su contraseña
- **WHEN** un operador ADMIN pide el enlace para un administrador con su primer acceso pendiente
- **THEN** el sistema responde 409 `ACCESO_PENDIENTE` y no se envía nada
