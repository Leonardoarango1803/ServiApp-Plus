## ADDED Requirements

### Requirement: Mes de inicio de un régimen acotado
El mes desde el que rige un régimen SHALL estar entre 2000-01 y 12 meses después del mes actual. Fuera de ese rango, el sistema MUST responder 400 en `desde`. Un régimen ya guardado con un inicio anterior a 2000-01 MUST calcular su calendario desde 2000-01.

#### Scenario: Régimen desde el año 0000
- **WHEN** un usuario registra el régimen RMT desde 0000-01
- **THEN** el sistema responde 400 en `desde` y el perfil no cambia

#### Scenario: Régimen desde dentro de dos años
- **WHEN** en 2027-03 un usuario registra el régimen RMT desde 2029-05
- **THEN** el sistema responde 400 en `desde`
