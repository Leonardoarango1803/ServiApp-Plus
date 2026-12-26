# tienda/traslados-sedes (delta)

## ADDED Requirements

### Requirement: Detalle de un traslado de otra sede
Consultar por su identificador un traslado que no sale de las sedes del usuario ni va hacia ellas MUST responder 404, igual que uno inexistente. Recibirlo o anularlo sin acceso SHALL seguir respondiendo 403 `SEDE_NO_PERMITIDA`.

#### Scenario: Traslado entre otras sedes
- **WHEN** un usuario con acceso solo a "NORTE" consulta un traslado de "CENTRO" a "MIRAFLORES"
- **THEN** recibe 404, con el mismo mensaje que un traslado inexistente

#### Scenario: Traslado hacia mi sede
- **WHEN** ese usuario consulta un traslado de "CENTRO" a "NORTE"
- **THEN** ve el detalle
