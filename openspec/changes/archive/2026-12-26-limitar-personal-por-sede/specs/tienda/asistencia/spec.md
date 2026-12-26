# tienda/asistencia (delta)

## ADDED Requirements

### Requirement: Asistencia de empleados de otra sede
Marcar o borrar la asistencia de un empleado, proponer sus marcas o atender una de sus alertas MUST responder 403 `SEDE_NO_PERMITIDA`, sin guardar nada, si el empleado es de una sede sin acceso para el usuario.

#### Scenario: Marca en otra sede
- **WHEN** un usuario con acceso solo a "NORTE" marca COMPLETO a un empleado de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el día sigue sin marca

#### Scenario: Propuesta para un empleado de otra sede
- **WHEN** ese usuario pide proponer las marcas de la semana de ese empleado
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no crea ninguna marca
