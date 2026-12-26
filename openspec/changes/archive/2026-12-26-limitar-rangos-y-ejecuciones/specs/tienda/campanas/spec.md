## ADDED Requirements

### Requirement: Duración máxima de una campaña
Una campaña SHALL durar hasta 366 días. Crearla o editarla con un período más largo MUST responder 400 en `hasta`.

#### Scenario: Campaña de dos años
- **WHEN** un usuario crea la campaña "Aniversario" del 2027-01-01 al 2028-12-31
- **THEN** el sistema responde 400 en `hasta` y no guarda la campaña
