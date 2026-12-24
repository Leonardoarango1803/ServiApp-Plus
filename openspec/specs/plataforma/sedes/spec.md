# plataforma/sedes Specification

## Purpose

Administra las sedes (locales) de una empresa: alta, edición, sede principal, desactivación y reactivación, con las validaciones que protegen la operación de cada sede.

## Requirements

### Requirement: Alta de sedes
Un usuario con CONFIGURACION:SEDES SHALL crear una sede con código único, nombre, dirección y teléfono opcional. La cantidad de sedes activas MUST respetar el límite SEDES del plan de la empresa; al superarlo, el alta se rechaza con 422 `LIMITE_PLAN`. Toda empresa MUST tener exactamente una sede principal activa, creada al aprovisionarla.

#### Scenario: Segunda sede
- **WHEN** una empresa con plan de límite 2 y una sede crea la sede "MIRAFLORES"
- **THEN** la sede queda activa, no principal, y aparece en el listado de sedes

#### Scenario: Límite del plan
- **WHEN** esa empresa intenta crear una tercera sede
- **THEN** recibe 422 `LIMITE_PLAN` y la sede no se crea

#### Scenario: Código repetido
- **WHEN** se crea una sede con un código que ya usa otra sede de la empresa
- **THEN** recibe 409 y la sede no se crea

### Requirement: Edición de una sede
Un usuario con CONFIGURACION:SEDES SHALL editar el nombre, la dirección y el teléfono de una sede con `PUT /api/v1/sedes/{sedeId}`. El código de la sede MUST NOT cambiar, porque forma parte de la numeración de sus documentos.

#### Scenario: Cambio de dirección
- **WHEN** se edita la dirección de la sede "MIRAFLORES"
- **THEN** la sede muestra la nueva dirección y sus documentos conservan su numeración

### Requirement: Cambio de sede principal
Un usuario con CONFIGURACION:SEDES SHALL marcar como principal otra sede activa. La sede que era principal MUST dejar de serlo en la misma operación, de modo que siempre haya una sola. Una sede inactiva MUST NOT ser principal.

#### Scenario: Nueva principal
- **WHEN** se marca como principal la sede "MIRAFLORES"
- **THEN** "MIRAFLORES" queda principal y la anterior principal queda como sede normal

#### Scenario: Sede inactiva
- **WHEN** se intenta marcar como principal una sede inactiva
- **THEN** recibe 409 `SEDE_INACTIVA` y la principal no cambia

### Requirement: Desactivación de una sede
Un usuario con CONFIGURACION:SEDES SHALL desactivar una sede con `PATCH /api/v1/sedes/{sedeId}/estado`. La desactivación MUST rechazarse con 409 `SEDE_CON_PENDIENTES`, indicando cada motivo, si la sede es la principal, si tiene una sesión de caja abierta, si tiene traslados sin recibir (como origen o destino) o si sus almacenes tienen stock. Al desactivarse, sus almacenes y sus opciones de recojo y zonas de reparto de la tienda web MUST quedar inactivos.

#### Scenario: Sede con caja abierta y stock
- **WHEN** se intenta desactivar una sede con una sesión de caja abierta y stock en su almacén
- **THEN** recibe 409 `SEDE_CON_PENDIENTES` con los motivos CAJA_ABIERTA y STOCK y la sede sigue activa

#### Scenario: Cierre de un local
- **WHEN** se desactiva una sede sin caja abierta, sin traslados pendientes y con sus almacenes en cero
- **THEN** la sede queda inactiva, sus almacenes y su recojo en la tienda web quedan inactivos y ya no se puede operar en ella

#### Scenario: Sede principal
- **WHEN** se intenta desactivar la sede principal
- **THEN** recibe 409 `SEDE_CON_PENDIENTES` con el motivo PRINCIPAL

### Requirement: Usuarios de una sede desactivada
Al desactivarse una sede, cada usuario que la tenía asignada MUST perderla. Si era su sede por defecto, su nueva sede por defecto SHALL ser otra de sus sedes o, si no le queda ninguna, la sede principal, que se le asigna.

#### Scenario: Cajero de la sede cerrada
- **WHEN** se desactiva la sede de un cajero que solo tenía esa sede
- **THEN** el cajero queda asignado a la sede principal como sede por defecto

### Requirement: Reactivación de una sede
Un usuario con CONFIGURACION:SEDES SHALL reactivar una sede inactiva si el límite SEDES del plan lo permite. Sus almacenes MUST seguir inactivos hasta que se reactiven uno por uno, y ningún usuario la recibe asignada automáticamente.

#### Scenario: Reapertura
- **WHEN** se reactiva una sede inactiva dentro del límite del plan
- **THEN** la sede queda activa, sin usuarios asignados y con sus almacenes inactivos

#### Scenario: Sin cupo en el plan
- **WHEN** se intenta reactivar una sede y el plan ya tiene todas sus sedes activas
- **THEN** recibe 422 `LIMITE_PLAN`

### Requirement: Operación en sedes inactivas
Una operación que registra datos en una sede inactiva (venta, sesión de caja, movimiento, compra, parámetro o almacén nuevo) MUST rechazarse con 409 `SEDE_INACTIVA`. Las consultas de datos históricos de una sede inactiva SHALL seguir disponibles para los usuarios con acceso a todas las sedes.

#### Scenario: Venta en una sede cerrada
- **WHEN** se registra una venta indicando una sede inactiva
- **THEN** recibe 409 `SEDE_INACTIVA`

#### Scenario: Historial de la sede cerrada
- **WHEN** un usuario con acceso a todas las sedes consulta las ventas del año pasado filtrando por la sede inactiva
- **THEN** obtiene esas ventas
