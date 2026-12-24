# Spec Delta

## Purpose

Define quiénes operan la plataforma y qué puede hacer cada uno, para repartir el trabajo entre administración, soporte y ventas sin compartir una sola cuenta con todos los permisos.

## ADDED Requirements

### Requirement: Cuentas de operador
Un operador ADMIN SHALL poder crear cuentas de operador con correo, nombre, rol (`ADMIN`, `SOPORTE` o `VENTAS`) y clave inicial, listarlas, cambiar su rol y desactivarlas o reactivarlas. Desactivar un operador SHALL revocar sus sesiones. La plataforma MUST conservar al menos un ADMIN activo. Un correo que ya es usuario de alguna empresa SHALL poder ser también operador.

#### Scenario: Crear un operador de soporte
- **WHEN** un ADMIN crea el operador "Luis" con rol SOPORTE
- **THEN** Luis puede iniciar sesión y su token lo identifica como operador de soporte

#### Scenario: Desactivar al último administrador
- **WHEN** el único ADMIN activo intenta cambiar su rol a VENTAS
- **THEN** el sistema responde 409 indicando que debe quedar al menos un administrador

#### Scenario: Operador desactivado
- **WHEN** un ADMIN desactiva a un operador con sesión abierta
- **THEN** sus sesiones se revocan y, si vuelve a iniciar sesión, su token ya no le da acceso a la API de plataforma

#### Scenario: Operador inicial
- **WHEN** la aplicación arranca con la cuenta de operador configurada por variables de entorno
- **THEN** esa cuenta existe como operador ADMIN

### Requirement: Permisos por rol de operador
Cada ruta de la API de plataforma SHALL exigir uno de los roles de operador y responder 403 a los demás. `ADMIN` SHALL poder todo, incluidos planes y módulos, parámetros globales, cronograma tributario, operadores, migraciones, anulación de pagos y eliminación de notas ajenas.

#### Scenario: Ventas no edita planes
- **WHEN** un operador VENTAS intenta cambiar el precio de un plan
- **THEN** el sistema responde 403

### Requirement: Alcance del rol VENTAS
El rol `VENTAS` SHALL poder listar y ver empresas, registrarlas, asignarles plan, registrar pagos, extender pruebas, suspender y reactivar, registrar notas, gestionar la implementación y asignar su responsable.

#### Scenario: Ventas suspende una empresa
- **WHEN** un operador VENTAS suspende una empresa ACTIVA con motivo
- **THEN** la empresa queda SUSPENDIDA

### Requirement: Alcance del rol SOPORTE
El rol `SOPORTE` SHALL poder listar y ver empresas con su historial, registrar notas, gestionar la implementación, abrir accesos de soporte, reintentar aprovisionamientos, ver inconsistencias de módulos y recalcular saldos.

#### Scenario: Soporte no registra pagos
- **WHEN** un operador SOPORTE intenta registrar un pago
- **THEN** el sistema responde 403

#### Scenario: Ventas registra un pago
- **WHEN** un operador VENTAS registra el pago de una empresa
- **THEN** el pago queda registrado con ese operador como autor
