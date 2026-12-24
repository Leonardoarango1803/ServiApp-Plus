# Spec Delta

## MODIFIED Requirements

### Requirement: Auditoría del acceso de soporte
Cada solicitud hecha con un token de soporte SHALL registrarse con el acceso, método, ruta, código de respuesta y fecha. Los cambios hechos con un acceso COMPLETO SHALL quedar firmados por el operador y SHALL aparecer en el registro de auditoría de la empresa con el operador y el acceso de soporte. Los operadores SHALL poder listar los accesos de una empresa con su registro, y la apertura y el cierre SHALL quedar en el historial de la empresa.

#### Scenario: Registro de lo consultado
- **WHEN** un operador con acceso consulta el stock y luego el kárdex de un producto
- **THEN** el registro del acceso tiene las dos solicitudes con su ruta, código 200 y hora

#### Scenario: Cambio firmado por el operador
- **WHEN** un operador con acceso COMPLETO corrige el precio de un producto
- **THEN** el producto queda modificado por el usuario del operador, el registro del acceso incluye la solicitud y la auditoría de la empresa tiene el cambio de precio con el operador y el acceso

## ADDED Requirements

### Requirement: Auditoría de la empresa vista por soporte
Un operador SHALL poder consultar la auditoría de una empresa solo con un token de un acceso abierto sobre ella, en modo LECTURA o COMPLETO. Cada consulta SHALL quedar en el registro de ese acceso.

#### Scenario: Consulta con acceso abierto
- **WHEN** un operador con un acceso de LECTURA abierto consulta la auditoría de la empresa
- **THEN** recibe los registros y el registro del acceso incluye esa consulta

#### Scenario: Consulta con el token de operador
- **WHEN** un operador consulta la auditoría de una empresa con su token de plataforma, sin un acceso abierto
- **THEN** no recibe ningún registro de auditoría
