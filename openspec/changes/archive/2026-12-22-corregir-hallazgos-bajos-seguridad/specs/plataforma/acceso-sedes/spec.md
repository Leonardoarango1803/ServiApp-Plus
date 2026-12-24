## ADDED Requirements

### Requirement: Cambios de sedes vigentes al confirmarse
Un cambio en las sedes asignadas a un usuario o en el estado de una sede MUST regir en la siguiente solicitud una vez confirmado. Una solicitud que corre a la vez que el cambio MUST NOT dejar guardado el acceso anterior. Con varias instancias del servidor, el retraso máximo SHALL ser de 10 segundos.

#### Scenario: Sede quitada con una consulta en curso
- **WHEN** el administrador le quita la sede NORTE a un usuario mientras ese usuario lista ventas de NORTE, y el usuario vuelve a listarlas después de confirmado el cambio
- **THEN** la segunda consulta responde 403 `SEDE_NO_PERMITIDA`

#### Scenario: Sede desactivada
- **WHEN** el administrador desactiva la sede NORTE y un usuario asignado a ella registra una venta en NORTE en la siguiente solicitud
- **THEN** el sistema rechaza la venta por la sede inactiva

#### Scenario: Otra instancia del servidor
- **WHEN** el cambio de sedes se confirma en una instancia y el usuario consulta en otra instancia 11 segundos después
- **THEN** la otra instancia ya aplica la asignación nueva
