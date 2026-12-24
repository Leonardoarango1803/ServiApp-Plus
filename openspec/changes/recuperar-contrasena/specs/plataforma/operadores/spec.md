# Delta: plataforma/operadores

## ADDED Requirements

### Requirement: Enlace de recuperación para un operador
Un operador ADMIN SHALL poder pedir que se envíe un enlace de recuperación a otro operador activo que ya creó su contraseña. El enlace MUST salir únicamente al correo de su cuenta, y la respuesta MUST NOT incluirlo. Los demás roles MUST recibir 403.

#### Scenario: Operador que olvidó su contraseña
- **WHEN** un ADMIN pide el enlace para un operador SOPORTE activo
- **THEN** el operador recibe el enlace en su correo y crea una contraseña nueva, con el mismo rol

#### Scenario: Operador desactivado
- **WHEN** un ADMIN pide el enlace para un operador desactivado
- **THEN** el sistema responde 409 y no se envía nada
