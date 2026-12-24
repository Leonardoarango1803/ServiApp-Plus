## ADDED Requirements

### Requirement: Sede en la configuración de entregas
Habilitar, cambiar o quitar el recojo de una sede, y crear o cambiar una zona de delivery, MUST exigir que el usuario tenga acceso a la sede indicada y, al cambiar una zona, también a la sede que la atiende hoy. Si no lo tiene, el sistema MUST responder 403 `SEDE_NO_PERMITIDA` sin cambiar nada.

#### Scenario: Recojo en una sede ajena
- **WHEN** un usuario con `TIENDA_WEB:CONFIGURAR` que solo tiene la sede "CENTRO" habilita, cambia o quita el recojo en la sede "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el recojo de "NORTE" no cambia

#### Scenario: Zona atendida por una sede ajena
- **WHEN** ese usuario crea una zona atendida por "NORTE", o cambia el costo de una zona que hoy atiende "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la zona no se crea ni cambia

#### Scenario: Mover una zona a una sede ajena
- **WHEN** ese usuario cambia una zona de "CENTRO" para que la atienda "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la zona sigue en "CENTRO"

#### Scenario: Usuario con todas las sedes
- **WHEN** un usuario con `CONFIGURACION:TODAS_LAS_SEDES` habilita el recojo en "NORTE"
- **THEN** el recojo queda habilitado
