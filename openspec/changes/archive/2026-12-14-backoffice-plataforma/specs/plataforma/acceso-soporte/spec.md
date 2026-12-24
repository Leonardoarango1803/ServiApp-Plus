# Spec Delta

## Purpose

Permite que el equipo de soporte entre a la cuenta de una empresa para revisar o corregir un problema sin pedir la clave de nadie, por un tiempo limitado, con un motivo y dejando registro de todo lo que hizo.

## ADDED Requirements

### Requirement: Apertura de un acceso de soporte
Un operador SOPORTE o ADMIN SHALL poder abrir un acceso de soporte a una empresa ACTIVA, VENCIDA o SUSPENDIDA con motivo obligatorio, duración de 15 a 240 minutos y modo `LECTURA` o `COMPLETO`. Un operador MUST tener a lo sumo un acceso abierto por empresa.

#### Scenario: Segundo acceso a la misma empresa
- **WHEN** un operador con un acceso abierto a una empresa pide otro a la misma empresa
- **THEN** el sistema responde 409 indicando el acceso abierto

### Requirement: Token del acceso de soporte
El acceso SHALL entregar un token de la empresa con todos los permisos de sus módulos activos, que vence al terminar el acceso y no se puede renovar. Con un acceso en modo `LECTURA`, toda escritura SHALL responder 403 `ACCESO_SOPORTE_LECTURA`.

#### Scenario: Acceso de lectura
- **WHEN** un operador SOPORTE abre un acceso de 30 minutos en modo LECTURA a una empresa con motivo "Revisar kárdex descuadrado"
- **THEN** recibe un token con el que puede consultar el kárdex de la empresa durante 30 minutos

#### Scenario: Escritura en modo lectura
- **WHEN** ese operador intenta registrar un ajuste de inventario con el token de lectura
- **THEN** el sistema responde 403 ACCESO_SOPORTE_LECTURA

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
Cada solicitud hecha con un token de soporte SHALL registrarse con el acceso, método, ruta, código de respuesta y fecha. Los cambios hechos con un acceso COMPLETO SHALL quedar firmados por el operador en la auditoría de la empresa. Los operadores SHALL poder listar los accesos de una empresa con su registro, y la apertura y el cierre SHALL quedar en el historial de la empresa.

#### Scenario: Registro de lo consultado
- **WHEN** un operador con acceso consulta el stock y luego el kárdex de un producto
- **THEN** el registro del acceso tiene las dos solicitudes con su ruta, código 200 y hora

#### Scenario: Cambio firmado por el operador
- **WHEN** un operador con acceso COMPLETO corrige el precio de un producto
- **THEN** el producto queda modificado por el usuario del operador y el registro del acceso incluye la solicitud

### Requirement: Control de la empresa sobre los accesos
Los usuarios de la empresa con `CONFIGURACION:USUARIOS` SHALL poder listar los accesos de soporte a su empresa (operador, motivo, modo, inicio, fin, estado y cantidad de solicitudes), ver el registro de cada uno, revocar un acceso abierto y cambiar `SOPORTE_ESCRITURA`. Un operador SHALL poder cerrar sus propios accesos antes de tiempo. Un acceso revocado o cerrado SHALL dejar de funcionar de inmediato.

#### Scenario: La empresa revoca un acceso
- **WHEN** el administrador de la empresa revoca un acceso abierto
- **THEN** la siguiente solicitud del operador con ese token responde 401 y el acceso aparece como revocado por la empresa

#### Scenario: Empresa revisa lo que hizo soporte
- **WHEN** el administrador de la empresa consulta un acceso cerrado
- **THEN** ve el motivo, el operador, el modo y cada solicitud registrada
