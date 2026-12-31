## ADDED Requirements

### Requirement: Sedes de un escenario guardado
Un escenario SHALL recordar las sedes con cuyas ventas se calculó, y compararse con lo vendido en esas mismas sedes. Un usuario sin acceso a todas ellas MUST NOT verlo en la lista, y leerlo, exportarlo, compararlo o eliminarlo MUST responder 404. Los escenarios guardados antes de este cambio cuentan como de todas las sedes.

#### Scenario: Escenario de toda la empresa
- **WHEN** el dueño guarda un escenario con las ventas de todas las tiendas y un usuario de NORTE pide la lista
- **THEN** el escenario no aparece

#### Scenario: Comparación del escenario de una tienda
- **WHEN** un usuario de NORTE guardó un escenario y el dueño lo compara con lo real
- **THEN** la comparación cuenta solo las ventas de NORTE
