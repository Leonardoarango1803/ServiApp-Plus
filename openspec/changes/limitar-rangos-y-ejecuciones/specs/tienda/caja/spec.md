## ADDED Requirements

### Requirement: Rango de la búsqueda de sesiones
La búsqueda de sesiones de caja SHALL abarcar hasta 92 días. Un rango más largo MUST responder 400 en `hasta`, sin consultar las sesiones.

#### Scenario: Búsqueda de un año
- **WHEN** un supervisor busca las sesiones del 2027-01-01 al 2027-12-31
- **THEN** el sistema responde 400 en `hasta`

#### Scenario: Búsqueda de un trimestre
- **WHEN** un supervisor busca las sesiones del 2027-01-01 al 2027-03-31
- **THEN** recibe las sesiones de ese trimestre como hoy
