## ADDED Requirements

### Requirement: Campaña con promociones y ventas de varias sedes
Los resultados de una campaña y su período base SHALL contar solo las ventas de las sedes del usuario. La campaña SHALL mostrar solo las promociones que el usuario puede ver, y editarla MUST conservar las demás. Cancelar una campaña, o vincularle o quitarle una promoción, SHALL exigir acceso a las sedes de las promociones que cambian; sin él MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada.

#### Scenario: Resultados desde una tienda
- **WHEN** la campaña vendió 70 unidades en CENTRO y 50 en NORTE, y un usuario de NORTE consulta sus resultados
- **THEN** ve 50 unidades, comparadas con el período base de NORTE

#### Scenario: Cancelar una campaña con una promoción de otra tienda
- **WHEN** un usuario de NORTE cancela una campaña que incluye una promoción de CENTRO
- **THEN** recibe 403, y la campaña y sus promociones siguen activas
