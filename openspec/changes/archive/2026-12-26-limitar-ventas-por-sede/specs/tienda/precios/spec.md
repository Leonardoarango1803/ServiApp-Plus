## ADDED Requirements

### Requirement: Cancelar el precio programado de una sede
Cancelar un cambio de precio programado para una sede SHALL exigir acceso a esa sede. Sin él MUST responder 403 `SEDE_NO_PERMITIDA` y el cambio MUST seguir pendiente. Cancelar un cambio del precio base sigue exigiendo solo el permiso.

#### Scenario: Cambio programado de otra tienda
- **WHEN** un usuario de NORTE cancela un cambio de precio programado para CENTRO
- **THEN** recibe 403 y el precio de CENTRO cambia en la fecha prevista
