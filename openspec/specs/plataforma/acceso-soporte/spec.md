# plataforma/acceso-soporte Specification

## Purpose

Permite que el equipo de soporte entre a la cuenta de una empresa para revisar o corregir un problema sin pedir la clave de nadie, por un tiempo limitado, con un motivo y dejando registro de todo lo que hizo.

## Requirements

### Requirement: Apertura de un acceso de soporte
Un operador SOPORTE o ADMIN SHALL poder abrir un acceso de soporte a una empresa ACTIVA, VENCIDA o SUSPENDIDA con motivo obligatorio, duración de 15 a 240 minutos y modo `LECTURA` o `COMPLETO`. Un operador MUST tener a lo sumo un acceso abierto por empresa.

#### Scenario: Segundo acceso a la misma empresa
- **WHEN** un operador con un acceso abierto a una empresa pide otro a la misma empresa
- **THEN** el sistema responde 409 indicando el acceso abierto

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

### Requirement: Modo completo consentido por la empresa
El modo `COMPLETO` SHALL exigir que la empresa tenga activado su parámetro `SOPORTE_ESCRITURA`, falso por defecto. Con un acceso completo, las reglas de estado de la empresa SHALL aplicarse igual que a sus usuarios.

#### Scenario: Modo completo no permitido
- **WHEN** un operador pide un acceso COMPLETO a una empresa con `SOPORTE_ESCRITURA` desactivado
- **THEN** el sistema responde 422 indicando que la empresa no permite soporte con escritura

#### Scenario: Acceso vencido
- **WHEN** pasaron los 30 minutos del acceso
- **THEN** cualquier solicitud con ese token responde 401 y el acceso aparece como vencido

#### Scenario: Empresa vencida en modo completo
- **WHEN** un operador con acceso COMPLETO intenta escribir en una empresa VENCIDA
- **THEN** el sistema responde 403 SUSCRIPCION_VENCIDA igual que a sus usuarios

### Requirement: Auditoría del acceso de soporte
Cada solicitud hecha con un token de soporte SHALL registrarse con el acceso, método, ruta, código de respuesta y fecha. Los cambios hechos con un acceso COMPLETO SHALL quedar firmados por el operador y SHALL aparecer en el registro de auditoría de la empresa con el operador y el acceso de soporte. Los operadores SHALL poder listar los accesos de una empresa con su registro, y la apertura y el cierre SHALL quedar en el historial de la empresa.

#### Scenario: Registro de lo consultado
- **WHEN** un operador con acceso consulta el stock y luego el kárdex de un producto
- **THEN** el registro del acceso tiene las dos solicitudes con su ruta, código 200 y hora

#### Scenario: Cambio firmado por el operador
- **WHEN** un operador con acceso COMPLETO corrige el precio de un producto
- **THEN** el producto queda modificado por el usuario del operador, el registro del acceso incluye la solicitud y la auditoría de la empresa tiene el cambio de precio con el operador y el acceso

### Requirement: Control de la empresa sobre los accesos
Los usuarios de la empresa con `CONFIGURACION:USUARIOS` SHALL poder listar los accesos de soporte a su empresa (operador, motivo, modo, inicio, fin, estado y cantidad de solicitudes), ver el registro de cada uno, revocar un acceso abierto y cambiar `SOPORTE_ESCRITURA`. Un operador SHALL poder cerrar sus propios accesos antes de tiempo. Un acceso revocado o cerrado SHALL dejar de funcionar de inmediato.

#### Scenario: La empresa revoca un acceso
- **WHEN** el administrador de la empresa revoca un acceso abierto
- **THEN** la siguiente solicitud del operador con ese token responde 401 y el acceso aparece como revocado por la empresa

#### Scenario: Empresa revisa lo que hizo soporte
- **WHEN** el administrador de la empresa consulta un acceso cerrado
- **THEN** ve el motivo, el operador, el modo y cada solicitud registrada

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

### Requirement: Auditoría de la empresa vista por soporte
Un operador SHALL poder consultar la auditoría de una empresa solo con un token de un acceso abierto sobre ella, en modo LECTURA o COMPLETO. Cada consulta SHALL quedar en el registro de ese acceso.

#### Scenario: Consulta con acceso abierto
- **WHEN** un operador con un acceso de LECTURA abierto consulta la auditoría de la empresa
- **THEN** recibe los registros y el registro del acceso incluye esa consulta

#### Scenario: Consulta con el token de operador
- **WHEN** un operador consulta la auditoría de una empresa con su token de plataforma, sin un acceso abierto
- **THEN** no recibe ningún registro de auditoría
