## ADDED Requirements

### Requirement: Fin del acceso al revocar al operador
Desactivar un operador o cambiar su rol SHALL cerrar en ese mismo momento todos sus accesos de soporte abiertos y dejar el cierre en el historial de cada empresa con el motivo. Un token de soporte MUST dejar de servir cuando su acceso está cerrado o cuando su operador ya no es un operador activo, aunque el token no haya vencido.

#### Scenario: Operador desactivado con un acceso abierto
- **WHEN** un ADMIN desactiva a un operador SOPORTE que tiene un acceso COMPLETO abierto a una empresa por 240 minutos
- **THEN** el acceso queda cerrado con motivo `OPERADOR_DESACTIVADO` en el historial de la empresa y la siguiente solicitud con su token responde 401

#### Scenario: Operador que cambia de rol
- **WHEN** un ADMIN cambia a VENTAS el rol de un operador SOPORTE con accesos abiertos a dos empresas
- **THEN** ambos accesos quedan cerrados con motivo `OPERADOR_CAMBIO_DE_ROL` y sus tokens responden 401

#### Scenario: Token de un operador inactivo sin acceso cerrado
- **WHEN** llega una solicitud con el token de un acceso todavía abierto cuyo operador ya no está activo
- **THEN** el sistema responde 401 y no establece la empresa de la solicitud

#### Scenario: La empresa ve el cierre
- **WHEN** el administrador de la empresa consulta sus accesos de soporte después de que el operador fue desactivado
- **THEN** el acceso aparece cerrado con la fecha y el motivo del cierre
