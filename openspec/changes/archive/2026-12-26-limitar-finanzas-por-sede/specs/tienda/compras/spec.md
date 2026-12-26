## ADDED Requirements

### Requirement: Préstamos visibles en una compra
El detalle de una compra SHALL mostrar solo los préstamos que la financian y que son de las sedes del usuario.

#### Scenario: Préstamo de otra sede
- **WHEN** un préstamo de CENTRO financia una compra de NORTE y la consulta un usuario de NORTE
- **THEN** el detalle de la compra no muestra ese préstamo
