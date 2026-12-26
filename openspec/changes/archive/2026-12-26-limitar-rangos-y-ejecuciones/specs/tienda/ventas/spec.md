## ADDED Requirements

### Requirement: Rango del listado de reportes diarios
El listado de reportes diarios SHALL abarcar hasta 92 días. Un rango más largo, o uno cuyo fin es anterior a su inicio, MUST responder 400 en `hasta`.

#### Scenario: Listado de dos años
- **WHEN** un usuario lista los reportes diarios del 2026-01-01 al 2027-12-31
- **THEN** el sistema responde 400 en `hasta`
