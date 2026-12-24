## MODIFIED Requirements

### Requirement: Token del acceso de soporte
El acceso SHALL entregar un token de la empresa con los permisos de sus módulos activos, que vence al terminar el acceso y no se puede renovar. El token MUST NOT incluir `CONFIGURACION:USUARIOS`, `CONFIGURACION:ROLES` ni `CONFIGURACION:EXPORTAR_DATOS`, en ningún modo. Así, el operador no puede crear ni cambiar usuarios, roles o invitaciones de la empresa, ni pedir o descargar su exportación de datos. Con un acceso en modo `LECTURA`, toda escritura SHALL responder 403 `ACCESO_SOPORTE_LECTURA`.

#### Scenario: Acceso de lectura
- **WHEN** un operador SOPORTE abre un acceso de 30 minutos en modo LECTURA a una empresa con motivo "Revisar kárdex descuadrado"
- **THEN** recibe un token con el que puede consultar el kárdex de la empresa durante 30 minutos

#### Scenario: Escritura en modo lectura
- **WHEN** ese operador intenta registrar un ajuste de inventario con el token de lectura
- **THEN** el sistema responde 403 ACCESO_SOPORTE_LECTURA

#### Scenario: Invitar un usuario con un acceso completo
- **WHEN** un operador con acceso COMPLETO a una empresa con `SOPORTE_ESCRITURA` activado intenta invitar un usuario con el rol "Administrador"
- **THEN** el sistema responde 403, no crea ninguna cuenta ni membresía y la solicitud queda en el registro del acceso

#### Scenario: Cambiar roles con un acceso completo
- **WHEN** ese operador intenta crear un rol o cambiar los roles de un usuario de la empresa
- **THEN** el sistema responde 403 y nada cambia

#### Scenario: Exportación de datos con un acceso de soporte
- **WHEN** un operador con un acceso de soporte, en cualquier modo, intenta pedir o descargar la exportación de datos de la empresa
- **THEN** el sistema responde 403
