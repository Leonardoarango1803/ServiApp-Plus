# tienda/almacenes-ubicaciones (delta)

## ADDED Requirements

### Requirement: Edición de almacenes de otra sede
Editar, activar o desactivar un almacén de una sede sin acceso para el usuario MUST responder 403 `SEDE_NO_PERMITIDA` y no cambiar nada. Cambiar un almacén de sede MUST exigir acceso a la sede actual y a la nueva, también si otra persona lo muda a la vez.

#### Scenario: Desactivar un almacén ajeno
- **WHEN** un usuario con acceso solo a "NORTE" desactiva un almacén de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el almacén sigue activo

#### Scenario: Traerse un almacén ajeno
- **WHEN** ese usuario edita un almacén vacío de "CENTRO" para pasarlo a "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el almacén sigue en "CENTRO"

### Requirement: Niveles de ubicación de toda la empresa
Cambiar los niveles de ubicación MUST exigir acceso a todas las sedes. Sin él, el sistema MUST responder 403 `SEDE_NO_PERMITIDA`. Consultarlos SHALL seguir permitido.

#### Scenario: Usuario de una sede
- **WHEN** un usuario con ALMACENES:EDITAR y acceso solo a "NORTE" cambia los niveles
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y los niveles no cambian
